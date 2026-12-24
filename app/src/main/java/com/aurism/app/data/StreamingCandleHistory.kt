package com.aurism.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Stateful, bounded history for one StreamingCandlePipeline collector.
 *
 * Pipeline events contain only candles completed by that individual quote.
 * This buffer combines those deltas with the forming candle for chart display.
 * Only closed candles are returned separately for downstream analysis.
 */
data class StreamingCandleHistorySnapshot(
    val status: MarketQuoteStreamStatus,
    val closedCandles: List<Candle>,
    val formingCandle: Candle?,
    val message: String
) {
    /** Chart display series; the final candle may still be forming. */
    val chartCandles: List<Candle>
        get() = if (formingCandle == null) closedCandles else closedCandles + formingCandle
}

class StreamingCandleHistory(
    private val maxCandles: Int = 250
) {
    private val closed = ArrayDeque<Candle>()
    private var forming: Candle? = null

    init {
        require(maxCandles >= 1) { "History capacity must be positive" }
    }

    /**
     * Applies one pipeline event. Invalid ordering or candle state is rejected
     * without mutating the last known-good history.
     */
    fun accept(state: StreamingCandlePipelineState): StreamingCandleHistorySnapshot {
        val incoming = state.completedCandles
        val candidateForming = state.currentCandle
        val lastClosedTimestamp = closed.lastOrNull()?.timestampMillis
        val previousFormingTimestamp = forming?.timestampMillis

        if (incoming.any { !it.isClosed } || candidateForming?.isClosed == true) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Pipeline candle close state is inconsistent")
        }
        if ((incoming + listOfNotNull(candidateForming)).any { !it.hasValidValues() }) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Candle contains invalid OHLC or volume values")
        }
        if (incoming.zipWithNext().any { (a, b) -> b.timestampMillis <= a.timestampMillis }) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Completed candles are not chronological")
        }
        if (incoming.any { candle -> lastClosedTimestamp != null && candle.timestampMillis <= lastClosedTimestamp }) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Completed candle duplicates or predates buffered history")
        }
        if (incoming.firstOrNull()?.let { first ->
                previousFormingTimestamp != null && first.timestampMillis < previousFormingTimestamp
            } == true) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Completed candle predates the forming candle")
        }
        val lastIncoming = incoming.lastOrNull()?.timestampMillis
        if (candidateForming != null) {
            when {
                lastIncoming != null && candidateForming.timestampMillis <= lastIncoming ->
                    return snapshot(MarketQuoteStreamStatus.INVALID, "Forming candle does not follow completed candles")
                previousFormingTimestamp != null && candidateForming.timestampMillis < previousFormingTimestamp ->
                    return snapshot(MarketQuoteStreamStatus.INVALID, "Forming candle predates the previous forming candle")
                previousFormingTimestamp == null && lastClosedTimestamp != null &&
                    candidateForming.timestampMillis <= lastClosedTimestamp ->
                    return snapshot(MarketQuoteStreamStatus.INVALID, "Forming candle duplicates or predates closed history")
            }
        }

        incoming.forEach { candle ->
            closed.addLast(candle)
            while (closed.size > maxCandles) closed.removeFirst()
        }
        forming = when {
            candidateForming == null -> if (incoming.isEmpty()) forming else null
            forming != null && forming?.timestampMillis == candidateForming.timestampMillis -> {
                // A restarted stream can resume inside the same candle bucket.
                // Preserve the already observed open/high/low instead of losing
                // pre-disconnect movement when the new aggregator starts fresh.
                val previous = requireNotNull(forming)
                candidateForming.copy(
                    open = previous.open,
                    high = maxOf(previous.high, candidateForming.high),
                    low = minOf(previous.low, candidateForming.low),
                    // Provider volume may be cumulative or incremental. Without
                    // an explicit provider contract, adding both values could
                    // double-count volume, so mark the merged value unknown.
                    volume = when {
                        previous.volume != null && candidateForming.volume != null -> null
                        else -> candidateForming.volume ?: previous.volume
                    }
                )
            }
            else -> candidateForming
        }

        return snapshot(state.status, state.message)
    }

    fun snapshot(
        status: MarketQuoteStreamStatus = MarketQuoteStreamStatus.UNAVAILABLE,
        message: String = "No stream updates"
    ) = StreamingCandleHistorySnapshot(status, closed.toList(), forming, message)

    /**
     * Accumulates pipeline deltas into chart-ready snapshots.
     * Use one history instance per collector; this stateful buffer is not shared.
     */
    fun observe(states: Flow<StreamingCandlePipelineState>): Flow<StreamingCandleHistorySnapshot> =
        states.map { state -> accept(state) }

    private fun Candle.hasValidValues(): Boolean {
        val prices = listOf(open, high, low, close)
        return timestampMillis >= 0L &&
            prices.all { it.isFinite() && it > 0.0 } &&
            high >= maxOf(open, close, low) &&
            low <= minOf(open, close, high) &&
            (volume == null || (volume.isFinite() && volume >= 0.0))
    }

    fun reset() {
        closed.clear()
        forming = null
    }
}

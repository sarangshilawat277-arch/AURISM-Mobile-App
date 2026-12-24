package com.aurism.app.data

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
        val lastKnownTimestamp = forming?.timestampMillis ?: closed.lastOrNull()?.timestampMillis

        if (incoming.any { !it.isClosed } || candidateForming?.isClosed == true) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Pipeline candle close state is inconsistent")
        }
        if (incoming.zipWithNext().any { (a, b) -> b.timestampMillis <= a.timestampMillis }) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Completed candles are not chronological")
        }
        if (incoming.any { candle -> lastKnownTimestamp != null && candle.timestampMillis <= lastKnownTimestamp }) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Completed candle duplicates or predates buffered history")
        }
        val lastIncoming = incoming.lastOrNull()?.timestampMillis ?: lastKnownTimestamp
        if (candidateForming != null && lastIncoming != null && candidateForming.timestampMillis <= lastIncoming) {
            return snapshot(MarketQuoteStreamStatus.INVALID, "Forming candle does not follow completed history")
        }

        incoming.forEach { candle ->
            closed.addLast(candle)
            while (closed.size > maxCandles) closed.removeFirst()
        }
        forming = candidateForming ?: forming?.takeIf { incoming.isEmpty() }

        return snapshot(state.status, state.message)
    }

    fun snapshot(
        status: MarketQuoteStreamStatus = MarketQuoteStreamStatus.UNAVAILABLE,
        message: String = "No stream updates"
    ) = StreamingCandleHistorySnapshot(status, closed.toList(), forming, message)

    fun reset() {
        closed.clear()
        forming = null
    }
}

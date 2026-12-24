package com.aurism.app.data

import com.aurism.app.IctAnalysisEngine
import com.aurism.app.IctAnalysisSnapshot

/**
 * Immutable, deterministic replay cursor over provider-confirmed closed candles.
 *
 * The replay window contains only candles at or before the cursor. A forming
 * candle is deliberately excluded so historical ICT review cannot see future
 * or incomplete information.
 */
class HistoricalCandleReplay private constructor(
    private val history: List<Candle>,
    val currentIndex: Int
) {
    val currentCandle: Candle
        get() = history[currentIndex]

    val visibleCandles: List<Candle>
        get() = history.take(currentIndex + 1)

    val isAtStart: Boolean
        get() = currentIndex == 0

    val isAtEnd: Boolean
        get() = currentIndex == history.lastIndex

    val totalCandles: Int
        get() = history.size

    /**
     * Runs the configured educational ICT engine against the replay window only.
     * The caller supplies a clock/freshness policy suitable for historical review;
     * no candle after [currentCandle] is passed to the engine.
     */
    suspend fun analyseCurrent(
        symbol: String,
        timeframe: String,
        engine: IctAnalysisEngine
    ): MarketDataResult<IctAnalysisSnapshot> {
        require(symbol.isNotBlank()) { "Symbol is required" }
        require(timeframe.isNotBlank()) { "Timeframe is required" }
        return engine.analyse(symbol, timeframe, visibleCandles)
    }

    /** Moves directly to a zero-based candle index within the replay history. */
    fun seekToIndex(index: Int): HistoricalCandleReplay {
        require(index in history.indices) { "Replay index is outside the available history" }
        return if (index == currentIndex) this else HistoricalCandleReplay(history, index)
    }

    fun stepForward(): HistoricalCandleReplay =
        if (isAtEnd) this else HistoricalCandleReplay(history, currentIndex + 1)

    fun stepBack(): HistoricalCandleReplay =
        if (isAtStart) this else HistoricalCandleReplay(history, currentIndex - 1)

    /**
     * Moves to the latest candle whose close timestamp is <= [timestampMillis].
     * Returns null when the requested time precedes the replay history.
     */
    fun seekTo(timestampMillis: Long): HistoricalCandleReplay? {
        val targetIndex = history.indexOfLast { it.timestampMillis <= timestampMillis }
        return if (targetIndex < 0) null else HistoricalCandleReplay(history, targetIndex)
    }

    companion object {
        /**
         * Creates a replay from chronologically ordered, closed candles only.
         * Throws IllegalArgumentException for empty, forming, duplicate, or
         * out-of-order input instead of silently changing the supplied series.
         */
        fun from(candles: List<Candle>): HistoricalCandleReplay {
            require(candles.isNotEmpty()) { "Replay requires at least one candle" }
            require(candles.all { it.isClosed }) { "Replay accepts closed candles only" }
            require(candles.all { candle ->
                val prices = listOf(candle.open, candle.high, candle.low, candle.close)
                candle.timestampMillis > 0L &&
                    prices.all { it.isFinite() && it > 0.0 } &&
                    candle.high >= maxOf(candle.open, candle.close, candle.low) &&
                    candle.low <= minOf(candle.open, candle.close, candle.high) &&
                    (candle.volume == null || (candle.volume.isFinite() && candle.volume >= 0.0))
            }) { "Replay contains invalid timestamp, OHLC or volume values" }
            require(candles.zipWithNext().all { (a, b) -> b.timestampMillis > a.timestampMillis }) {
                "Replay candles must have strictly increasing timestamps"
            }
            return HistoricalCandleReplay(candles.toList(), 0)
        }
    }
}

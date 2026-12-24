package com.aurism.app.data

/** Stable, presentation-ready facts for inspecting one chart candle. */
data class CandleInspection(
    val direction: Direction,
    val isClosed: Boolean,
    val range: Double,
    val body: Double,
    val volume: Double?
) {
    enum class Direction { BULLISH, BEARISH }

    companion object {
        fun from(candle: Candle): CandleInspection {
            require(candle.open.isFinite() && candle.high.isFinite() &&
                candle.low.isFinite() && candle.close.isFinite()) {
                "Candle prices must be finite"
            }
            require(candle.high >= candle.low &&
                candle.high >= maxOf(candle.open, candle.close) &&
                candle.low <= minOf(candle.open, candle.close)) {
                "Candle OHLC values are inconsistent"
            }
            require(candle.volume == null || (candle.volume.isFinite() && candle.volume >= 0.0)) {
                "Candle volume must be finite and non-negative"
            }
            return CandleInspection(
                direction = if (candle.close >= candle.open) Direction.BULLISH else Direction.BEARISH,
                isClosed = candle.isClosed,
                range = candle.high - candle.low,
                body = kotlin.math.abs(candle.close - candle.open),
                volume = candle.volume
            )
        }
    }
}

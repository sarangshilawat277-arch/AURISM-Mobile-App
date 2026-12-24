package com.aurism.app.data

/** Stable, presentation-ready facts for inspecting one chart candle. */
data class CandleInspection(
    val direction: Direction,
    val isClosed: Boolean,
    val range: Double,
    val body: Double,
    val volume: Double?
) {
    enum class Direction { BULLISH, BEARISH, DOJI }

    companion object {
        fun from(candle: Candle): CandleInspection {
            require(candle.timestampMillis >= 0L) {
                "Candle timestamp must be non-negative"
            }
            require(candle.open.isFinite() && candle.high.isFinite() &&
                candle.low.isFinite() && candle.close.isFinite()) {
                "Candle prices must be finite"
            }
            require(candle.open > 0.0 && candle.high > 0.0 &&
                candle.low > 0.0 && candle.close > 0.0) {
                "Candle prices must be positive"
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
                direction = when {
                    candle.close > candle.open -> Direction.BULLISH
                    candle.close < candle.open -> Direction.BEARISH
                    else -> Direction.DOJI
                },
                isClosed = candle.isClosed,
                range = candle.high - candle.low,
                body = kotlin.math.abs(candle.close - candle.open),
                volume = candle.volume
            )
        }
    }
}

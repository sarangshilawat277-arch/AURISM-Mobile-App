package com.aurism.app

/**
 * Pure viewport calculations shared by chart gestures and explicit zoom controls.
 * Keeps candle-window and pan bounds consistent and prevents invalid gesture
 * values from poisoning the chart's remembered zoom state.
 */
internal object ChartViewport {
    private const val MIN_VISIBLE_CANDLES = 10
    private const val MAX_VISIBLE_CANDLES = 250
    private const val MIN_ZOOM = 0.4f
    private const val MAX_ZOOM = 4f
    private const val DEFAULT_ZOOM = 1f

    fun normalizeZoomFactor(value: Float): Float =
        if (value.isFinite()) value.coerceIn(MIN_ZOOM, MAX_ZOOM) else DEFAULT_ZOOM

    fun visibleCandleCount(baseVisibleCandles: Int, zoomFactor: Float): Int {
        require(baseVisibleCandles in MIN_VISIBLE_CANDLES..MAX_VISIBLE_CANDLES) {
            "Base visible candle count must be between $MIN_VISIBLE_CANDLES and $MAX_VISIBLE_CANDLES"
        }
        return (baseVisibleCandles / normalizeZoomFactor(zoomFactor))
            .toInt().coerceIn(MIN_VISIBLE_CANDLES, MAX_VISIBLE_CANDLES)
    }

    fun maxPanOffset(candleCount: Int, visibleCount: Int): Int {
        require(candleCount >= 0) { "Candle count cannot be negative" }
        require(visibleCount in MIN_VISIBLE_CANDLES..MAX_VISIBLE_CANDLES) {
            "Visible candle count must be between $MIN_VISIBLE_CANDLES and $MAX_VISIBLE_CANDLES"
        }
        return (candleCount - visibleCount).coerceAtLeast(0)
    }

    fun clampPanOffset(offset: Int, candleCount: Int, visibleCount: Int): Int =
        offset.coerceIn(0, maxPanOffset(candleCount, visibleCount))

    /** Moves through available history without integer overflow. Positive deltas show older candles. */
    fun panBy(offset: Int, delta: Int, candleCount: Int, visibleCount: Int): Int {
        val maximum = maxPanOffset(candleCount, visibleCount)
        return (offset.toLong() + delta.toLong())
            .coerceIn(0L, maximum.toLong())
            .toInt()
    }
}

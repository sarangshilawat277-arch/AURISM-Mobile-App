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

    /** Calculates a horizontal price-grid value without multiplying the range before scaling. */
    fun priceAtFraction(high: Double, range: Double, fraction: Double): Double? {
        if (!high.isFinite() || !range.isFinite() || range < 0.0 ||
            !fraction.isFinite() || fraction !in 0.0..1.0
        ) return null
        val price = high - range * fraction
        return price.takeIf { it.isFinite() }
    }

    /** Returns a usable horizontal candle slot width for the chart's plot area. */
    fun slotWidthForPlot(plotWidth: Float, visibleCount: Int): Float? {
        if (!plotWidth.isFinite() || plotWidth <= 0f || visibleCount <= 0) return null
        val slotWidth = plotWidth / visibleCount
        return slotWidth.takeIf { it.isFinite() && it > 0f }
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

    /** Maps a horizontal chart tap to its absolute visible candle index. */
    fun candleIndexAtX(x: Float, plotLeft: Float, plotRight: Float, visibleStartIndex: Int, visibleCount: Int, candleCount: Int): Int? {
        require(visibleStartIndex >= 0) { "Visible start index cannot be negative" }
        require(visibleCount >= 0) { "Visible candle count cannot be negative" }
        require(candleCount >= 0) { "Candle count cannot be negative" }
        if (!x.isFinite() || !plotLeft.isFinite() || !plotRight.isFinite() || plotRight <= plotLeft) return null
        if (visibleCount == 0 || x < plotLeft || x > plotRight) return null
        val endExclusive = (visibleStartIndex.toLong() + visibleCount).coerceAtMost(candleCount.toLong()).toInt()
        if (visibleStartIndex >= endExclusive) return null
        val plotWidth = plotRight - plotLeft
        if (!plotWidth.isFinite() || plotWidth <= 0f) return null
        val slotWidth = plotWidth / visibleCount
        if (!slotWidth.isFinite() || slotWidth <= 0f) return null
        val availableCount = endExclusive - visibleStartIndex
        val localIndex = ((x - plotLeft) / slotWidth).toInt()
            .coerceIn(0, availableCount - 1)
        return (visibleStartIndex.toLong() + localIndex.toLong())
            .takeIf { it < endExclusive.toLong() }
            ?.toInt()
    }
    /** Maps a tap inside the plot rectangle to its absolute visible candle index. */
    fun candleIndexAtPoint(
        x: Float,
        y: Float,
        plotLeft: Float,
        plotRight: Float,
        plotTop: Float,
        plotBottom: Float,
        visibleStartIndex: Int,
        visibleCount: Int,
        candleCount: Int
    ): Int? {
        if (!y.isFinite() || !plotTop.isFinite() || !plotBottom.isFinite()) return null
        if (plotBottom <= plotTop || y < plotTop || y > plotBottom) return null
        return candleIndexAtX(x, plotLeft, plotRight, visibleStartIndex, visibleCount, candleCount)
    }

    /** Returns the adjacent visible candle timestamp, or null for a missing selection/boundary. */
    fun adjacentCandleTimestamp(
        timestamps: List<Long>,
        selectedTimestampMillis: Long,
        direction: Int
    ): Long? {
        require(direction == -1 || direction == 1) { "Direction must be -1 or 1" }
        val selectedIndex = timestamps.indexOf(selectedTimestampMillis)
        if (selectedIndex < 0) return null
        return timestamps.getOrNull(selectedIndex + direction)
    }

    /** Moves through available history without integer overflow. Positive deltas show older candles. */
    fun panBy(offset: Int, delta: Int, candleCount: Int, visibleCount: Int): Int {
        val maximum = maxPanOffset(candleCount, visibleCount)
        return (offset.toLong() + delta.toLong())
            .coerceIn(0L, maximum.toLong())
            .toInt()
    }
    /** Accumulates horizontal drag input while bounding it to useful retained history. */
    fun boundedDragRemainder(
        currentRemainder: Float,
        deltaPx: Float,
        slotWidth: Float,
        candleCount: Int
    ): Float {
        require(candleCount >= 0) { "Candle count cannot be negative" }
        if (!currentRemainder.isFinite() || !deltaPx.isFinite() ||
            !slotWidth.isFinite() || slotWidth <= 0f
        ) return 0f
        if (candleCount == 0) return 0f
        val maxUsefulDrag = slotWidth * candleCount.coerceAtMost(MAX_VISIBLE_CANDLES).coerceAtLeast(1)
        if (!maxUsefulDrag.isFinite()) return 0f
        val accumulated = currentRemainder - deltaPx
        if (!accumulated.isFinite()) return 0f
        return accumulated.coerceIn(-maxUsefulDrag, maxUsefulDrag)
    }

    /** Converts a bounded drag remainder to a safe whole-candle shift. */
    fun candleShiftForDrag(remainder: Float, slotWidth: Float): Int {
        if (!remainder.isFinite() || !slotWidth.isFinite() || slotWidth <= 0f) return 0
        return (remainder / slotWidth).coerceIn(-MAX_VISIBLE_CANDLES.toFloat(), MAX_VISIBLE_CANDLES.toFloat())
            .toInt()
    }

}

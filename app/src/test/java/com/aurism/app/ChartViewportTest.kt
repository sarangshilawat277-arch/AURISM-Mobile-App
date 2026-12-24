package com.aurism.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ChartViewportTest {

    @Test
    fun visibleCandleCountUsesBaseWindowAtDefaultZoom() {
        assertEquals(60, ChartViewport.visibleCandleCount(60, 1f))
    }

    @Test
    fun zoomInReducesVisibleCandleCount() {
        assertEquals(15, ChartViewport.visibleCandleCount(60, 4f))
    }

    @Test
    fun zoomOutIncreasesVisibleCandleCountWithinLimit() {
        assertEquals(150, ChartViewport.visibleCandleCount(60, 0.4f))
    }

    @Test
    fun invalidZoomFallsBackToDefault() {
        assertEquals(1f, ChartViewport.normalizeZoomFactor(Float.NaN), 0.0001f)
        assertEquals(1f, ChartViewport.normalizeZoomFactor(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(1f, ChartViewport.normalizeZoomFactor(Float.NEGATIVE_INFINITY), 0.0001f)
    }

    @Test
    fun zoomIsClampedToSupportedRange() {
        assertEquals(0.4f, ChartViewport.normalizeZoomFactor(0.1f), 0.0001f)
        assertEquals(4f, ChartViewport.normalizeZoomFactor(8f), 0.0001f)
    }

    @Test
    fun panOffsetIsClampedToAvailableHistory() {
        assertEquals(40, ChartViewport.clampPanOffset(90, candleCount = 100, visibleCount = 60))
        assertEquals(0, ChartViewport.clampPanOffset(-5, candleCount = 100, visibleCount = 60))
        assertEquals(0, ChartViewport.clampPanOffset(20, candleCount = 40, visibleCount = 60))
    }

    @Test(expected = IllegalArgumentException::class)
    fun visibleCandleCountRejectsInvalidBaseWindow() {
        ChartViewport.visibleCandleCount(5, 1f)
    }

    @Test
    fun slotWidthForPlotRejectsInvalidGeometryAndCalculatesValidSlots() {
        assertEquals(20f, ChartViewport.slotWidthForPlot(100f, 5)!!, 0.001f)
        assertEquals(null, ChartViewport.slotWidthForPlot(0f, 5))
        assertEquals(null, ChartViewport.slotWidthForPlot(-1f, 5))
        assertEquals(null, ChartViewport.slotWidthForPlot(Float.NaN, 5))
        assertEquals(null, ChartViewport.slotWidthForPlot(Float.POSITIVE_INFINITY, 5))
        assertEquals(Float.MAX_VALUE, ChartViewport.slotWidthForPlot(Float.MAX_VALUE, 1)!!, 0f)
        assertEquals(null, ChartViewport.slotWidthForPlot(100f, 0))
        assertEquals(null, ChartViewport.slotWidthForPlot(100f, -1))
    }

    @Test
    fun priceGridInterpolationAvoidsIntermediateOverflow() {
        val high = Double.MAX_VALUE * 0.9
        val low = Double.MAX_VALUE * 0.1
        val range = high - low
        assertEquals(high, ChartViewport.priceAtFraction(high, range, 0.0)!!, 0.0)
        assertEquals(high - range * 0.5, ChartViewport.priceAtFraction(high, range, 0.5)!!, 0.0)
        assertEquals(low, ChartViewport.priceAtFraction(high, range, 1.0)!!, Math.ulp(low) * 2.0)
    }

    @Test
    fun priceGridInterpolationRejectsInvalidInputs() {
        assertEquals(null, ChartViewport.priceAtFraction(Double.NaN, 1.0, 0.5))
        assertEquals(null, ChartViewport.priceAtFraction(10.0, Double.POSITIVE_INFINITY, 0.5))
        assertEquals(null, ChartViewport.priceAtFraction(10.0, -1.0, 0.5))
        assertEquals(null, ChartViewport.priceAtFraction(10.0, 1.0, Double.NaN))
        assertEquals(null, ChartViewport.priceAtFraction(10.0, 1.0, -0.1))
        assertEquals(null, ChartViewport.priceAtFraction(10.0, 1.0, 1.1))
    }

    @Test
    fun maxPanOffsetMatchesScrollableHistory() {
        assertEquals(40, ChartViewport.maxPanOffset(candleCount = 100, visibleCount = 60))
        assertEquals(0, ChartViewport.maxPanOffset(candleCount = 40, visibleCount = 60))
    }

    @Test(expected = IllegalArgumentException::class)
    fun maxPanOffsetRejectsNegativeCandleCount() {
        ChartViewport.maxPanOffset(candleCount = -1, visibleCount = 60)
    }

    @Test(expected = IllegalArgumentException::class)
    fun maxPanOffsetRejectsInvalidVisibleWindow() {
        ChartViewport.maxPanOffset(candleCount = 100, visibleCount = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun clampPanOffsetRejectsNegativeCandleCount() {
        ChartViewport.clampPanOffset(offset = 0, candleCount = -1, visibleCount = 60)
    }

    @Test
    fun candleInspectionNavigationMovesWithinVisibleHistory() {
        val timestamps = listOf(100L, 200L, 300L)
        assertEquals(100L, ChartViewport.adjacentCandleTimestamp(timestamps, 200L, -1))
        assertEquals(300L, ChartViewport.adjacentCandleTimestamp(timestamps, 200L, 1))
    }

    @Test
    fun candleInspectionNavigationStopsAtEdgesAndRejectsMissingSelection() {
        val timestamps = listOf(100L, 200L, 300L)
        assertEquals(null, ChartViewport.adjacentCandleTimestamp(timestamps, 100L, -1))
        assertEquals(null, ChartViewport.adjacentCandleTimestamp(timestamps, 300L, 1))
        assertEquals(null, ChartViewport.adjacentCandleTimestamp(timestamps, 999L, 1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun candleInspectionNavigationRejectsInvalidDirection() {
        ChartViewport.adjacentCandleTimestamp(listOf(100L), 100L, 0)
    }

    @Test
    fun panByMovesTowardOlderAndNewerCandlesWithinBounds() {
        assertEquals(10, ChartViewport.panBy(0, 10, candleCount = 100, visibleCount = 60))
        assertEquals(5, ChartViewport.panBy(10, -5, candleCount = 100, visibleCount = 60))
        assertEquals(40, ChartViewport.panBy(35, 10, candleCount = 100, visibleCount = 60))
        assertEquals(0, ChartViewport.panBy(5, -10, candleCount = 100, visibleCount = 60))
    }

    @Test
    fun panByHandlesExtremeDeltasWithoutOverflow() {
        assertEquals(40, ChartViewport.panBy(20, Int.MAX_VALUE, 100, 60))
        assertEquals(0, ChartViewport.panBy(20, Int.MIN_VALUE, 100, 60))
    }

    @Test
    fun boundedDragRemainderLimitsInputToUsefulHistory() {
        assertEquals(250f, ChartViewport.boundedDragRemainder(0f, -10000f, 1f, 500), 0.001f)
        assertEquals(-250f, ChartViewport.boundedDragRemainder(0f, 10000f, 1f, 500), 0.001f)
        assertEquals(12f, ChartViewport.boundedDragRemainder(10f, -2f, 4f, 20), 0.001f)
    }

    @Test
    fun boundedDragRemainderRejectsNonFiniteAndInvalidGestureValues() {
        assertEquals(0f, ChartViewport.boundedDragRemainder(Float.NaN, 1f, 4f, 20), 0.001f)
        assertEquals(0f, ChartViewport.boundedDragRemainder(0f, Float.POSITIVE_INFINITY, 4f, 20), 0.001f)
        assertEquals(0f, ChartViewport.boundedDragRemainder(0f, 1f, Float.NaN, 20), 0.001f)
        assertEquals(0f, ChartViewport.boundedDragRemainder(0f, 1f, 0f, 20), 0.001f)
        assertEquals(0f, ChartViewport.boundedDragRemainder(5f, -2f, 4f, 0), 0.001f)
        assertEquals(0f, ChartViewport.boundedDragRemainder(Float.MAX_VALUE, -Float.MAX_VALUE, 1f, 20), 0.001f)
        assertEquals(0f, ChartViewport.boundedDragRemainder(0f, 1f, Float.MAX_VALUE, 250), 0.001f)
    }

    @Test
    fun candleShiftForDragHandlesExtremeAndInvalidValues() {
        assertEquals(250, ChartViewport.candleShiftForDrag(Float.MAX_VALUE, 0.01f))
        assertEquals(-250, ChartViewport.candleShiftForDrag(-Float.MAX_VALUE, 0.01f))
        assertEquals(0, ChartViewport.candleShiftForDrag(Float.NaN, 1f))
        assertEquals(0, ChartViewport.candleShiftForDrag(10f, 0f))
    }

    @Test
    fun chartTapMapsToVisibleAbsoluteCandleIndex() {
        assertEquals(10, ChartViewport.candleIndexAtX(0f, 0f, 100f, 10, 5, 30))
        assertEquals(12, ChartViewport.candleIndexAtX(50f, 0f, 100f, 10, 5, 30))
        assertEquals(14, ChartViewport.candleIndexAtX(100f, 0f, 100f, 10, 5, 30))
    }

    @Test
    fun chartTapRejectsPointsOutsidePlotAndEmptyHistory() {
        assertEquals(null, ChartViewport.candleIndexAtX(-1f, 0f, 100f, 0, 5, 5))
        assertEquals(null, ChartViewport.candleIndexAtX(101f, 0f, 100f, 0, 5, 5))
        assertEquals(null, ChartViewport.candleIndexAtX(50f, 0f, 100f, 0, 0, 0))
        assertEquals(null, ChartViewport.candleIndexAtX(Float.NaN, 0f, 100f, 0, 5, 5))
        assertEquals(null, ChartViewport.candleIndexAtX(0f, -Float.MAX_VALUE, Float.MAX_VALUE, 0, 5, 5))
    }

    @Test
    fun chartTapRejectsHeaderAndFooterOutsidePlotHeight() {
        assertEquals(null, ChartViewport.candleIndexAtPoint(50f, 9f, 0f, 100f, 10f, 90f, 0, 5, 5))
        assertEquals(null, ChartViewport.candleIndexAtPoint(50f, 91f, 0f, 100f, 10f, 90f, 0, 5, 5))
        assertEquals(2, ChartViewport.candleIndexAtPoint(50f, 50f, 0f, 100f, 10f, 90f, 0, 5, 5))
    }

    @Test
    fun chartTapRejectsInvalidVerticalCoordinatesAndBounds() {
        assertEquals(null, ChartViewport.candleIndexAtPoint(Float.NaN, 50f, 0f, 100f, 10f, 90f, 0, 5, 5))
        assertEquals(null, ChartViewport.candleIndexAtPoint(50f, Float.POSITIVE_INFINITY, 0f, 100f, 10f, 90f, 0, 5, 5))
        assertEquals(null, ChartViewport.candleIndexAtPoint(50f, 50f, 0f, 100f, 90f, 10f, 0, 5, 5))
        assertEquals(0, ChartViewport.candleIndexAtPoint(0f, 10f, 0f, 100f, 10f, 90f, 0, 5, 5))
        assertEquals(4, ChartViewport.candleIndexAtPoint(100f, 90f, 0f, 100f, 10f, 90f, 0, 5, 5))
    }

    @Test
    fun chartTapDoesNotReturnIndexBeyondAvailableCandles() {
        assertEquals(4, ChartViewport.candleIndexAtX(99f, 0f, 100f, 4, 1, 5))
    }

    @Test
    fun chartTapClampsToAvailableHistoryWithoutIntegerOverflow() {
        assertEquals(
            Int.MAX_VALUE - 1,
            ChartViewport.candleIndexAtX(
                100f, 0f, 100f, Int.MAX_VALUE - 1, 10, Int.MAX_VALUE
            )
        )
    }
}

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

}

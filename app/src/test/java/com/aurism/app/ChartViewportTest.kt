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
        assertEquals(1f, ChartViewport.normalizeZoomFactor(Float.NaN))
        assertEquals(1f, ChartViewport.normalizeZoomFactor(Float.POSITIVE_INFINITY))
        assertEquals(1f, ChartViewport.normalizeZoomFactor(Float.NEGATIVE_INFINITY))
    }

    @Test
    fun zoomIsClampedToSupportedRange() {
        assertEquals(0.4f, ChartViewport.normalizeZoomFactor(0.1f))
        assertEquals(4f, ChartViewport.normalizeZoomFactor(8f))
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
}

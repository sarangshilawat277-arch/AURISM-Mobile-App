package com.aurism.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CandleInspectionTest {
    private fun candle(
        timestampMillis: Long = 60_000L,
        open: Double = 100.0,
        high: Double = 108.0,
        low: Double = 96.0,
        close: Double = 105.0,
        volume: Double? = 42.0,
        isClosed: Boolean = true
    ) = Candle(timestampMillis, open, high, low, close, volume, isClosed)

    @Test
    fun bullishCandleReportsDirectionRangeBodyAndVolume() {
        val result = CandleInspection.from(candle())
        assertEquals(CandleInspection.Direction.BULLISH, result.direction)
        assertEquals(12.0, result.range, 0.0)
        assertEquals(5.0, result.body, 0.0)
        assertEquals(42.0, result.volume!!, 0.0)
        assertTrue(result.isClosed)
    }

    @Test
    fun bearishCandleReportsAbsoluteBodySize() {
        val result = CandleInspection.from(candle(open = 105.0, close = 100.0))
        assertEquals(CandleInspection.Direction.BEARISH, result.direction)
        assertEquals(5.0, result.body, 0.0)
    }

    @Test
    fun dojiIsClassifiedAsBullishWithoutInventingBodySize() {
        val result = CandleInspection.from(candle(open = 100.0, close = 100.0))
        assertEquals(CandleInspection.Direction.BULLISH, result.direction)
        assertEquals(0.0, result.body, 0.0)
    }

    @Test
    fun formingCandleStateAndMissingVolumeArePreserved() {
        val result = CandleInspection.from(candle(volume = null, isClosed = false))
        assertFalse(result.isClosed)
        assertNull(result.volume)
    }

    @Test(expected = IllegalArgumentException::class)
    fun inconsistentOhlcIsRejected() {
        CandleInspection.from(candle(high = 104.0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonFiniteVolumeIsRejected() {
        CandleInspection.from(candle(volume = Double.NaN))
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroPriceIsRejected() {
        CandleInspection.from(candle(open = 0.0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativePriceIsRejected() {
        CandleInspection.from(candle(low = -1.0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeTimestampIsRejected() {
        CandleInspection.from(candle(timestampMillis = -1L))
    }
}

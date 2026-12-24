package com.aurism.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FourHourCandleAggregatorTest {
    private val hour = 60L * 60L * 1_000L

    @Test
    fun combinesFourConsecutiveClosedHourlyCandles() {
        val input = (1L..4L).map { index ->
            candle(index * hour, open = 100.0 + index, high = 110.0 + index,
                low = 90.0 - index, close = 105.0 + index, volume = index.toDouble())
        }

        val result = FourHourCandleAggregator.aggregate(input)
        val candle = result.candles.single()

        assertEquals(4L * hour, candle.timestampMillis)
        assertEquals(101.0, candle.open, 0.0)
        assertEquals(114.0, candle.high, 0.0)
        assertEquals(86.0, candle.low, 0.0)
        assertEquals(109.0, candle.close, 0.0)
        assertEquals(10.0, candle.volume!!, 0.0)
        assertTrue(candle.isClosed)
        assertEquals(0, result.skippedIncompleteBuckets)
    }

    @Test
    fun skipsIncompleteBucketsWithoutInventingCandles() {
        val input = listOf(
            candle(hour, 100.0, 101.0, 99.0, 100.5),
            candle(2 * hour, 100.5, 102.0, 100.0, 101.0),
            candle(4 * hour, 101.0, 103.0, 100.5, 102.0),
            candle(5 * hour, 102.0, 104.0, 101.0, 103.0),
            candle(6 * hour, 103.0, 105.0, 102.0, 104.0),
            candle(7 * hour, 104.0, 106.0, 103.0, 105.0),
            candle(8 * hour, 105.0, 107.0, 104.0, 106.0)
        )

        val result = FourHourCandleAggregator.aggregate(input)

        assertEquals(1, result.candles.size)
        assertEquals(8 * hour, result.candles.single().timestampMillis)
        assertEquals(1, result.skippedIncompleteBuckets)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFormingHourlyCandles() {
        FourHourCandleAggregator.aggregate(
            (1L..4L).map { candle(it * hour, 100.0, 101.0, 99.0, 100.5, closed = it != 4L) }
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMissingHourlyIntervalsWhenInputIsMalformedByDuplicateClose() {
        FourHourCandleAggregator.aggregate(
            listOf(
                candle(hour, 100.0, 101.0, 99.0, 100.5),
                candle(2 * hour, 100.5, 102.0, 100.0, 101.0),
                candle(2 * hour, 101.0, 103.0, 100.5, 102.0),
                candle(4 * hour, 102.0, 104.0, 101.0, 103.0)
            )
        )
    }

    @Test
    fun leavesVolumeUnknownWhenAnyHourlyVolumeIsMissing() {
        val input = (1L..4L).map { index ->
            candle(index * hour, 100.0, 101.0, 99.0, 100.5,
                volume = if (index == 2L) null else 1.0)
        }
        val result = FourHourCandleAggregator.aggregate(input)
        assertEquals(null, result.candles.single().volume)
        assertFalse(result.candles.isEmpty())
    }

    private fun candle(
        closeTime: Long,
        open: Double,
        high: Double,
        low: Double,
        close: Double,
        volume: Double? = null,
        closed: Boolean = true
    ) = Candle(closeTime, open, high, low, close, volume, closed)
}

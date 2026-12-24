package com.aurism.app.data

import org.junit.Assert.assertTrue
import org.junit.Test

class HistoricalCandleReplayTimestampTest {
    @Test
    fun rejectsZeroTimestampConsistentlyWithMarketDataValidator() {
        val candle = Candle(
            timestampMillis = 0L,
            open = 2000.0,
            high = 2001.0,
            low = 1999.0,
            close = 2000.5,
            isClosed = true
        )

        val validation = MarketDataValidator.validateCandles(listOf(candle))
        assertTrue(validation.any { it.contains("invalid timestamp") })

        try {
            HistoricalCandleReplay.from(listOf(candle))
            throw AssertionError("Replay must reject a zero timestamp")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("timestamp"))
        }
    }
}

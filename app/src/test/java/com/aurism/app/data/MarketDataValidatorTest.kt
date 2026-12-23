package com.aurism.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketDataValidatorTest {

    @Test
    fun acceptsChronologicalValidCandles() {
        val candles = listOf(
            Candle(1_000L, 100.0, 105.0, 98.0, 103.0, 12.0),
            Candle(2_000L, 103.0, 108.0, 101.0, 106.0, 9.0)
        )

        assertTrue(MarketDataValidator.areCandlesValid(candles))
    }

    @Test
    fun rejectsOutOfOrderCandles() {
        val candles = listOf(
            Candle(2_000L, 100.0, 105.0, 98.0, 103.0),
            Candle(1_000L, 103.0, 108.0, 101.0, 106.0)
        )

        assertFalse(MarketDataValidator.areCandlesValid(candles))
    }

    @Test
    fun rejectsImpossibleOhlcRange() {
        val candle = Candle(
            timestampMillis = 1_000L,
            open = 100.0,
            high = 99.0,
            low = 98.0,
            close = 101.0
        )

        assertFalse(MarketDataValidator.areCandlesValid(listOf(candle)))
    }

    @Test
    fun rejectsQuoteWhereBidExceedsAsk() {
        val quote = MarketQuote(
            symbol = "XAUUSD",
            bid = 2_050.0,
            ask = 2_049.0,
            last = 2_049.5,
            timestampMillis = 1_000L,
            source = "test-provider"
        )

        assertFalse(MarketDataValidator.isQuoteValid(quote))
    }

    @Test
    fun acceptsValidQuote() {
        val quote = MarketQuote(
            symbol = "XAUUSD",
            bid = 2_049.0,
            ask = 2_049.5,
            last = 2_049.2,
            timestampMillis = 1_000L,
            source = "test-provider"
        )

        assertTrue(MarketDataValidator.isQuoteValid(quote))
    }
}

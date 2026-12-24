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
    fun rejectsDuplicateCandleTimestamps() {
        val candles = listOf(
            Candle(1_000L, 100.0, 105.0, 98.0, 103.0),
            Candle(1_000L, 103.0, 108.0, 101.0, 106.0)
        )

        assertFalse(MarketDataValidator.areCandlesValid(candles))
        assertTrue(
            MarketDataValidator.validateCandles(candles)
                .any { it.contains("not strictly later") }
        )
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
    fun acceptsFreshQuoteWithinAgeLimit() {
        val quote = MarketQuote("XAUUSD", 2049.0, 2049.5, 2049.2, 59_000L, "test-provider")

        assertTrue(MarketDataValidator.validateQuoteFreshness(quote, nowMillis = 100_000L).isEmpty())
    }

    @Test
    fun rejectsStaleQuote() {
        val quote = MarketQuote("XAUUSD", 2049.0, 2049.5, 2049.2, 1_000L, "test-provider")

        assertTrue(
            MarketDataValidator.validateQuoteFreshness(quote, nowMillis = 100_000L)
                .contains("Quote is stale")
        )
    }

    @Test
    fun rejectsQuoteTooFarInFuture() {
        val quote = MarketQuote("XAUUSD", 2049.0, 2049.5, 2049.2, 106_000L, "test-provider")

        assertTrue(
            MarketDataValidator.validateQuoteFreshness(quote, nowMillis = 100_000L)
                .contains("Quote timestamp is ahead of the current time")
        )
    }

    @Test
    fun acceptsSmallFutureClockSkewWithinTolerance() {
        val quote = MarketQuote("XAUUSD", 2049.0, 2049.5, 2049.2, 103_000L, "test-provider")

        assertTrue(MarketDataValidator.validateQuoteFreshness(quote, nowMillis = 100_000L).isEmpty())
    }

    @Test
    fun acceptsFutureTimestampWithinToleranceNearLongBoundary() {
        val quote = MarketQuote("XAUUSD", 2049.0, 2049.5, 2049.2, Long.MAX_VALUE, "test-provider")

        assertTrue(
            MarketDataValidator.validateQuoteFreshness(
                quote,
                nowMillis = Long.MAX_VALUE - 2_000L
            ).isEmpty()
        )
    }

    @Test
    fun rejectsFutureTimestampBeyondToleranceNearLongBoundary() {
        val quote = MarketQuote("XAUUSD", 2049.0, 2049.5, 2049.2, Long.MAX_VALUE, "test-provider")

        assertTrue(
            MarketDataValidator.validateQuoteFreshness(
                quote,
                nowMillis = Long.MAX_VALUE - 10_000L
            ).contains("Quote timestamp is ahead of the current time")
        )
    }

    @Test
    fun rejectsZeroTimestampDuringFreshnessValidation() {
        val quote = MarketQuote("XAUUSD", null, null, 2049.2, 0L, "test-provider")

        assertTrue(
            MarketDataValidator.validateQuoteFreshness(quote, nowMillis = 100_000L)
                .contains("Quote timestamp is invalid")
        )
    }

    @Test
    fun rejectsMinimumLongTimestampWithoutOverflow() {
        val quote = MarketQuote("XAUUSD", null, null, 2049.2, Long.MIN_VALUE, "test-provider")

        assertTrue(
            MarketDataValidator.validateQuoteFreshness(quote, nowMillis = 100_000L)
                .contains("Quote timestamp is invalid")
        )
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

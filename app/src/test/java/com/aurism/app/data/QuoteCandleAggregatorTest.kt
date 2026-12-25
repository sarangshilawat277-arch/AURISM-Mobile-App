package com.aurism.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteCandleAggregatorTest {
    private val minute = 60_000L

    @Test
    fun buildsOhlcFromQuotesInSameInterval() {
        val aggregator = QuoteCandleAggregator("XAUUSD", "1m")
        aggregator.accept(quote(100_000L, 2000.0))
        aggregator.accept(quote(110_000L, 2003.0))
        val update = aggregator.accept(quote(119_000L, 1998.0))

        assertTrue(update.accepted)
        assertEquals(120_000L, update.currentCandle?.timestampMillis)
        assertEquals(2000.0, update.currentCandle?.open ?: 0.0, 0.0)
        assertEquals(2003.0, update.currentCandle?.high ?: 0.0, 0.0)
        assertEquals(1998.0, update.currentCandle?.low ?: 0.0, 0.0)
        assertEquals(1998.0, update.currentCandle?.close ?: 0.0, 0.0)
        assertFalse(update.currentCandle?.isClosed ?: true)
    }

    @Test
    fun closesCandleOnlyWhenQuoteEntersNextBucket() {
        val aggregator = QuoteCandleAggregator("XAUUSD", "1m")
        aggregator.accept(quote(100_000L, 2000.0))
        val rollover = aggregator.accept(quote(160_000L, 2001.0))

        assertEquals(1, rollover.completedCandles.size)
        assertTrue(rollover.completedCandles.single().isClosed)
        assertEquals(120_000L, rollover.completedCandles.single().timestampMillis)
        assertEquals(180_000L, rollover.currentCandle?.timestampMillis)
        assertFalse(rollover.currentCandle?.isClosed ?: true)
    }

    @Test
    fun doesNotInventCandlesForMissingIntervals() {
        val aggregator = QuoteCandleAggregator("XAUUSD", "1m")
        aggregator.accept(quote(65_000L, 2000.0))
        val update = aggregator.accept(quote(305_000L, 2005.0))

        assertEquals(1, update.completedCandles.size)
        assertEquals(120_000L, update.completedCandles.single().timestampMillis)
        assertEquals(360_000L, update.currentCandle?.timestampMillis)
    }

    @Test
    fun rejectsWrongSymbolInvalidAndOutOfOrderQuotes() {
        val aggregator = QuoteCandleAggregator("XAUUSD", "1m")
        val first = aggregator.accept(quote(100_000L, 2000.0))
        val wrongSymbol = aggregator.accept(quote(110_000L, 2001.0, symbol = "EURUSD"))
        val outOfOrder = aggregator.accept(quote(90_000L, 1999.0))
        val invalid = aggregator.accept(quote(120_000L, Double.NaN))

        assertTrue(first.accepted)
        assertFalse(wrongSymbol.accepted)
        assertFalse(outOfOrder.accepted)
        assertFalse(invalid.accepted)
        assertEquals(120_000L, aggregator.currentCandle()?.timestampMillis)
        assertNull(wrongSymbol.completedCandles.firstOrNull())
    }

    @Test
    fun rejectsTimestampWhoseCandleCloseWouldOverflow() {
        val aggregator = QuoteCandleAggregator("XAUUSD", "1m")
        val update = aggregator.accept(quote(Long.MAX_VALUE, 2000.0))

        assertFalse(update.accepted)
        assertNull(update.currentCandle)
        assertTrue(update.rejectionReason?.contains("close timestamp") == true)
    }

    @Test
    fun supportsEveryDashboardTimeframeAndResetsState() {
        listOf("1m", "5m", "15m", "30m", "1H", "4H", "1D").forEach { timeframe ->
            val aggregator = QuoteCandleAggregator("XAUUSD", timeframe)
            assertTrue(aggregator.accept(quote(minute, 2000.0)).accepted)
            assertTrue(aggregator.currentCandle() != null)
            aggregator.reset()
            assertNull(aggregator.currentCandle())
        }
    }

    private fun quote(timestamp: Long, last: Double, symbol: String = "XAUUSD") =
        MarketQuote(symbol, 1999.9, 2000.1, last, timestamp, "test-provider")
}

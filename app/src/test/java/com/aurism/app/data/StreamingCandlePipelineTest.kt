package com.aurism.app.data

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingCandlePipelineTest {
    private val now = 300_000L

    @Test
    fun streamsQuotesIntoFormingAndCompletedCandles() = runBlocking {
        val states = pipeline().observe(repository(listOf(
            success(100_000L, 2000.0),
            success(110_000L, 2002.0),
            success(160_000L, 2001.0)
        )), "XAUUSD", "1m").toList()

        assertEquals(4, states.size)
        assertEquals(MarketQuoteStreamStatus.CONNECTED, states[0].status)
        assertFalse(states[0].currentCandle?.isClosed ?: true)
        assertEquals(1, states[2].completedCandles.size)
        assertTrue(states[2].completedCandles.single().isClosed)
        assertEquals(2002.0, states[2].completedCandles.single().high, 0.0)
        assertFalse(states[2].currentCandle?.isClosed ?: true)
        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, states[3].status)
        assertEquals("Quote stream ended", states[3].message)
    }

    @Test
    fun duplicateSnapshotKeepsFeedConnectedWithoutDuplicatingCandleUpdate() = runBlocking {
        val repeated = success(100_000L, 2000.0)
        val states = pipeline().observe(repository(listOf(
            repeated,
            repeated,
            success(110_000L, 2002.0)
        )), "XAUUSD", "1m").toList()

        assertEquals(MarketQuoteStreamStatus.CONNECTED, states[0].status)
        assertEquals(MarketQuoteStreamStatus.CONNECTED, states[1].status)
        assertTrue(states[1].message.contains("no newer snapshot"))
        assertEquals(states[0].currentCandle, states[1].currentCandle)
        assertTrue(states[1].completedCandles.isEmpty())
        assertEquals(MarketQuoteStreamStatus.CONNECTED, states[2].status)
        assertEquals(2002.0, states[2].currentCandle?.close ?: 0.0, 0.0)
    }

    @Test
    fun recoversConnectedStatusWhenSameCachedSnapshotReturnsAfterFailure() = runBlocking {
        val repeated = success(100_000L, 2000.0)
        val states = pipeline().observe(repository(listOf(
            repeated,
            MarketDataResult.Failure("temporary request failure"),
            repeated
        )), "XAUUSD", "1m").toList()

        assertEquals(MarketQuoteStreamStatus.CONNECTED, states[0].status)
        assertEquals(MarketQuoteStreamStatus.ERROR, states[1].status)
        assertEquals(MarketQuoteStreamStatus.CONNECTED, states[2].status)
        assertEquals(states[0].currentCandle, states[2].currentCandle)
    }

    @Test
    fun doesNotExposeInvalidQuotesAsCandles() = runBlocking {
        val states = pipeline().observe(repository(listOf(
            success(290_000L, 2000.0),
            MarketDataResult.Success(quote(100_000L, Double.NaN))
        )), "XAUUSD", "1m").toList()

        assertEquals(MarketQuoteStreamStatus.CONNECTED, states[0].status)
        assertEquals(MarketQuoteStreamStatus.INVALID, states[1].status)
        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, states[2].status)
        assertNull(states[1].completedCandles.firstOrNull())
        assertEquals(300_000L, states[1].currentCandle?.timestampMillis)
    }

    @Test
    fun preservesUnavailableAndErrorStates() = runBlocking {
        val states = pipeline().observe(repository(listOf(
            MarketDataResult.Unavailable("No provider"),
            MarketDataResult.Failure("Connection failed")
        )), "XAUUSD", "1m").toList()

        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, states[0].status)
        assertEquals(MarketQuoteStreamStatus.ERROR, states[1].status)
        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, states[2].status)
        assertNull(states[0].currentCandle)
        assertNull(states[1].currentCandle)
    }

    private fun pipeline() = StreamingCandlePipeline(
        MarketQuoteStreamMonitor(nowMillis = { now }, maxAgeMillis = 300_000L)
    )

    private fun success(timestamp: Long, price: Double) =
        MarketDataResult.Success(quote(timestamp, price))

    private fun quote(timestamp: Long, price: Double) =
        MarketQuote("XAUUSD", 1999.9, 2000.1, price, timestamp, "test-provider")

    private fun repository(events: List<MarketDataResult<MarketQuote>>) =
        object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = events.asFlow()
        }
}

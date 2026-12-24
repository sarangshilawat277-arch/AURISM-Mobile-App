package com.aurism.app.data

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarketQuoteStreamMonitorTest {

    private val now = 1_800_000_000_000L

    @Test
    fun emitsOnlyFreshValidatedQuotesAsConnected() = runBlocking {
        val quote = quote(timestamp = now)
        val states = monitor().observe(repository(listOf(MarketDataResult.Success(quote))), "XAUUSD").toList()

        assertEquals(1, states.size)
        assertEquals(MarketQuoteStreamStatus.CONNECTED, states.single().status)
        assertEquals(quote, states.single().quote)
    }

    @Test
    fun rejectsStaleAndWrongSymbolQuotesWithoutExposingPrices() = runBlocking {
        val stale = quote(timestamp = now - 120_000L)
        val wrongSymbol = quote(symbol = "EURUSD", timestamp = now)
        val states = monitor().observe(
            repository(listOf(MarketDataResult.Success(stale), MarketDataResult.Success(wrongSymbol))),
            "XAUUSD"
        ).toList()

        assertEquals(MarketQuoteStreamStatus.STALE, states[0].status)
        assertEquals(MarketQuoteStreamStatus.INVALID, states[1].status)
        assertNull(states[0].quote)
        assertNull(states[1].quote)
    }

    @Test
    fun preservesProviderUnavailableAndFailureStates() = runBlocking {
        val unavailable = MarketDataResult.Unavailable("Provider disconnected")
        val failure = MarketDataResult.Failure("Provider error")
        val states = monitor().observe(repository(listOf(unavailable, failure)), "XAUUSD").toList()

        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, states[0].status)
        assertEquals(MarketQuoteStreamStatus.ERROR, states[1].status)
        assertNull(states[0].quote)
        assertNull(states[1].quote)
    }

    private fun monitor() = MarketQuoteStreamMonitor(nowMillis = { now })

    private fun quote(
        symbol: String = "XAUUSD",
        timestamp: Long
    ) = MarketQuote(symbol, 2000.0, 2000.5, 2000.25, timestamp, "test-provider")

    private fun repository(events: List<MarketDataResult<MarketQuote>>) =
        object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = events.asFlow()
        }
}

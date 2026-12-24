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

        assertEquals(2, states.size)
        assertEquals(MarketQuoteStreamStatus.CONNECTED, states[0].status)
        assertEquals(quote, states[0].quote)
        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, states[1].status)
        assertEquals("Quote stream ended", states[1].message)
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
        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, states[2].status)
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
        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, states[2].status)
        assertNull(states[0].quote)
        assertNull(states[1].quote)
    }


    @Test
    fun convertsUnexpectedStreamTerminationIntoErrorState() = runBlocking {
        val brokenRepository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = kotlinx.coroutines.flow.flow<MarketDataResult<MarketQuote>> {
                throw IllegalStateException("Socket closed")
            }
        }

        val states = monitor().observe(brokenRepository, "XAUUSD").toList()

        assertEquals(1, states.size)
        assertEquals(MarketQuoteStreamStatus.ERROR, states.single().status)
        assertEquals("Socket closed", states.single().message)
        assertNull(states.single().quote)
    }

    @Test
    fun doesNotConvertCoroutineCancellationIntoFeedError() = runBlocking {
        val cancelledRepository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = kotlinx.coroutines.flow.flow<MarketDataResult<MarketQuote>> {
                throw kotlinx.coroutines.CancellationException("Caller cancelled")
            }
        }

        try {
            monitor().observe(cancelledRepository, "XAUUSD").toList()
            throw AssertionError("Cancellation must propagate")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            assertEquals("Caller cancelled", cancelled.message)
        }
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
    
    @Test
    fun silentProviderStreamBecomesErrorAfterIdleTimeout() = runBlocking {
        val silentRepository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = kotlinx.coroutines.flow.flow<MarketDataResult<MarketQuote>> {
                kotlinx.coroutines.awaitCancellation()
            }
        }
        val states = MarketQuoteStreamMonitor(
            nowMillis = { now },
            idleTimeoutMillis = 25L
        ).observe(silentRepository, "XAUUSD").toList()

        assertEquals(1, states.size)
        assertEquals(MarketQuoteStreamStatus.ERROR, states.single().status)
        assertEquals("Quote stream inactive for 25ms", states.single().message)
        assertNull(states.single().quote)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveIdleTimeout() {
        MarketQuoteStreamMonitor(idleTimeoutMillis = 0L)
    }

}

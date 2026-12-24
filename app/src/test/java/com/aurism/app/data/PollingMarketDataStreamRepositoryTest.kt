package com.aurism.app.data

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PollingMarketDataStreamRepositoryTest {

    @Test
    fun emitsOnlyRealRepositoryResultsAtConfiguredPollingCadence() = runBlocking {
        val calls = AtomicInteger()
        val quoteRepository = repository {
            calls.incrementAndGet()
            MarketDataResult.Success(
                MarketQuote(
                    symbol = "XAUUSD",
                    bid = null,
                    ask = null,
                    last = 2000.0,
                    timestampMillis = System.currentTimeMillis(),
                    source = "test-reference"
                )
            )
        }

        val events = PollingMarketDataStreamRepository(
            quoteRepository = quoteRepository,
            pollIntervalMillis = 1L
        ).observeQuotes("XAUUSD").take(3).toList()

        assertEquals(3, calls.get())
        assertEquals(3, events.size)
        assertTrue(events.all { it is MarketDataResult.Success })
    }

    @Test
    fun reportsRepositoryFailuresWithoutInventingAQuote() = runBlocking {
        val calls = AtomicInteger()
        val quoteRepository = repository {
            if (calls.incrementAndGet() == 1) {
                throw IllegalStateException("offline")
            }
            MarketDataResult.Unavailable("provider stale")
        }

        val events = PollingMarketDataStreamRepository(
            quoteRepository = quoteRepository,
            pollIntervalMillis = 1L
        ).observeQuotes("XAUUSD").take(2).toList()

        assertEquals(2, calls.get())
        assertTrue(events[0] is MarketDataResult.Failure)
        assertTrue(events[1] is MarketDataResult.Unavailable)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroPollingInterval() {
        PollingMarketDataStreamRepository(repository { MarketDataResult.Unavailable("unused") }, 0L)
    }

    private fun repository(
        getQuote: suspend () -> MarketDataResult<MarketQuote>
    ) = object : MarketDataRepository {
        override suspend fun getQuote(symbol: String) = getQuote()
        override suspend fun getCandles(request: CandleRequest) =
            MarketDataResult.Unavailable("Candles are not provided by this quote-only test source")
    }
}

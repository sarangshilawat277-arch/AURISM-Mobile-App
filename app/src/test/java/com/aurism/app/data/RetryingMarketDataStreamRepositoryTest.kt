package com.aurism.app.data

import java.io.IOException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryingMarketDataStreamRepositoryTest {

    @Test
    fun retriesTransportExceptionThenEmitsProviderQuote() = runBlocking {
        var attempts = 0
        val upstream = repository {
            flow {
                attempts += 1
                if (attempts < 3) throw IOException("temporary disconnect")
                emit(MarketDataResult.Success(quote()))
            }
        }
        val retrying = RetryingMarketDataStreamRepository(
            upstream = upstream,
            maxRetries = 2,
            initialDelayMillis = 0,
            maxDelayMillis = 0
        )
        val received = mutableListOf<MarketDataResult<MarketQuote>>()

        retrying.observeQuotes("XAUUSD").collect { received += it }

        assertEquals(3, attempts)
        assertEquals(1, received.size)
        assertTrue(received.single() is MarketDataResult.Success)
    }

    @Test
    fun retriesSynchronousStreamCreationException() = runBlocking {
        var attempts = 0
        val upstream = repository {
            attempts += 1
            if (attempts < 3) throw IOException("stream setup failed")
            flow { emit(MarketDataResult.Success(quote())) }
        }
        val retrying = RetryingMarketDataStreamRepository(
            upstream = upstream,
            maxRetries = 2,
            initialDelayMillis = 0,
            maxDelayMillis = 0
        )
        val received = mutableListOf<MarketDataResult<MarketQuote>>()

        retrying.observeQuotes("XAUUSD").collect { received += it }

        assertEquals(3, attempts)
        assertEquals(1, received.size)
        assertTrue(received.single() is MarketDataResult.Success)
    }

    @Test
    fun stopsAfterConfiguredRetryLimit() = runBlocking {
        var attempts = 0
        val upstream = repository {
            flow<MarketDataResult<MarketQuote>> {
                attempts += 1
                throw IOException("provider unavailable")
            }
        }
        val retrying = RetryingMarketDataStreamRepository(
            upstream = upstream,
            maxRetries = 2,
            initialDelayMillis = 0,
            maxDelayMillis = 0
        )
        var caught: Throwable? = null

        try {
            retrying.observeQuotes("XAUUSD").collect()
        } catch (error: Throwable) {
            caught = error
        }

        assertEquals(3, attempts)
        assertTrue(caught is IOException)
    }

    @Test
    fun propagatesCancellationWithoutRetrying() = runBlocking {
        var attempts = 0
        val upstream = repository {
            flow<MarketDataResult<MarketQuote>> {
                attempts += 1
                throw kotlinx.coroutines.CancellationException("collector cancelled")
            }
        }
        val retrying = RetryingMarketDataStreamRepository(
            upstream = upstream,
            maxRetries = 3,
            initialDelayMillis = 0,
            maxDelayMillis = 0
        )
        var caught: Throwable? = null

        try {
            retrying.observeQuotes("XAUUSD").collect()
        } catch (error: Throwable) {
            caught = error
        }

        assertEquals(1, attempts)
        assertTrue(caught is kotlinx.coroutines.CancellationException)
    }

    @Test
    fun doesNotRetryOrdinaryUnavailableResult() = runBlocking {
        var attempts = 0
        val upstream = repository {
            flow {
                attempts += 1
                emit(MarketDataResult.Unavailable("provider says unavailable"))
            }
        }
        val retrying = RetryingMarketDataStreamRepository(
            upstream = upstream,
            maxRetries = 3,
            initialDelayMillis = 0,
            maxDelayMillis = 0
        )
        val received = mutableListOf<MarketDataResult<MarketQuote>>()

        retrying.observeQuotes("XAUUSD").collect { received += it }

        assertEquals(1, attempts)
        assertTrue(received.single() is MarketDataResult.Unavailable)
    }

    private fun repository(
        observe: (String) -> kotlinx.coroutines.flow.Flow<MarketDataResult<MarketQuote>>
    ) = object : MarketDataStreamRepository {
        override fun observeQuotes(symbol: String) = observe(symbol)
    }

    private fun quote() = MarketQuote(
        symbol = "XAUUSD",
        bid = 2000.0,
        ask = 2000.2,
        last = 2000.1,
        timestampMillis = 100_000L,
        source = "test-provider"
    )
}

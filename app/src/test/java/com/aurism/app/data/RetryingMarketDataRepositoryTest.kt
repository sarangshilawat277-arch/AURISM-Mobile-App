package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryingMarketDataRepositoryTest {

    @Test
    fun retriesTransientQuoteFailuresUntilSuccess() = runBlocking {
        var calls = 0
        val delegate = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> {
                calls++
                return if (calls < 3) {
                    MarketDataResult.Failure("Temporary timeout")
                } else {
                    MarketDataResult.Success(MarketQuote(symbol, 2000.0, 2000.5, 2000.25, 1_700_000_000_000L, "fixture"))
                }
            }

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Unavailable("Not used")
        }

        val result = RetryingMarketDataRepository(
            delegate,
            MarketDataRetryPolicy(maxAttempts = 3, initialDelayMillis = 0, maxDelayMillis = 0)
        ).getQuote("XAUUSD")

        assertTrue(result is MarketDataResult.Success)
        assertEquals(3, calls)
    }

    @Test
    fun stopsAfterMaximumAttempts() = runBlocking {
        var calls = 0
        val delegate = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> {
                calls++
                return MarketDataResult.Failure("Still unavailable")
            }

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Unavailable("Not used")
        }

        val result = RetryingMarketDataRepository(
            delegate,
            MarketDataRetryPolicy(maxAttempts = 2, initialDelayMillis = 0, maxDelayMillis = 0)
        ).getQuote("XAUUSD")

        assertTrue(result is MarketDataResult.Failure)
        assertEquals(2, calls)
    }

    @Test
    fun doesNotRetryExplicitlyUnavailableFeed() = runBlocking {
        var calls = 0
        val delegate = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> {
                calls++
                return MarketDataResult.Unavailable("No provider configured")
            }

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Unavailable("Not used")
        }

        val result = RetryingMarketDataRepository(
            delegate,
            MarketDataRetryPolicy(maxAttempts = 4, initialDelayMillis = 0, maxDelayMillis = 0)
        ).getQuote("XAUUSD")

        assertTrue(result is MarketDataResult.Unavailable)
        assertEquals(1, calls)
    }

    @Test
    fun propagatesCoroutineCancellation() = runBlocking {
        val delegate = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                throw CancellationException("Cancelled by caller")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Unavailable("Not used")
        }

        try {
            RetryingMarketDataRepository(
                delegate,
                MarketDataRetryPolicy(maxAttempts = 3, initialDelayMillis = 0, maxDelayMillis = 0)
            ).getQuote("XAUUSD")
            throw AssertionError("Cancellation should propagate")
        } catch (cancelled: CancellationException) {
            assertEquals("Cancelled by caller", cancelled.message)
        }
    }

    @Test
    fun usesCappedExponentialBackoff() {
        val policy = MarketDataRetryPolicy(
            maxAttempts = 5,
            initialDelayMillis = 250,
            maxDelayMillis = 1_000
        )

        assertEquals(250L, policy.delayBeforeRetryMillis(1))
        assertEquals(500L, policy.delayBeforeRetryMillis(2))
        assertEquals(1_000L, policy.delayBeforeRetryMillis(3))
        assertEquals(1_000L, policy.delayBeforeRetryMillis(4))
    }
}

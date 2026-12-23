package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Adds bounded retry behaviour around read-only market-data requests.
 *
 * Explicitly unavailable sources are not retried: retrying cannot make an
 * unconfigured or unsupported feed appear. Transient failures are retried
 * with bounded exponential backoff. Coroutine cancellation always propagates.
 */
data class MarketDataRetryPolicy(
    val maxAttempts: Int = 3,
    val initialDelayMillis: Long = 500L,
    val maxDelayMillis: Long = 3_000L
) {
    init {
        require(maxAttempts >= 1) { "At least one attempt is required" }
        require(initialDelayMillis >= 0L) { "Initial delay cannot be negative" }
        require(maxDelayMillis >= initialDelayMillis) { "Maximum delay must be at least the initial delay" }
    }

    fun delayBeforeRetryMillis(failedAttempt: Int): Long {
        require(failedAttempt >= 1) { "Failed attempt must be positive" }
        var delay = initialDelayMillis
        repeat((failedAttempt - 1).coerceAtMost(30)) {
            delay = (delay * 2L).coerceAtMost(maxDelayMillis)
        }
        return delay.coerceAtMost(maxDelayMillis)
    }
}

class RetryingMarketDataRepository(
    private val delegate: MarketDataRepository,
    private val policy: MarketDataRetryPolicy = MarketDataRetryPolicy()
) : MarketDataRepository {

    override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
        execute { delegate.getQuote(symbol) }

    override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
        execute { delegate.getCandles(request) }

    private suspend fun <T> execute(
        request: suspend () -> MarketDataResult<T>
    ): MarketDataResult<T> {
        var attempt = 1
        while (true) {
            val result = try {
                request()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                MarketDataResult.Failure(error.message ?: "Unexpected market-data provider error")
            }

            if (result !is MarketDataResult.Failure || attempt >= policy.maxAttempts) {
                return result
            }

            delay(policy.delayBeforeRetryMillis(attempt))
            attempt++
        }
    }
}

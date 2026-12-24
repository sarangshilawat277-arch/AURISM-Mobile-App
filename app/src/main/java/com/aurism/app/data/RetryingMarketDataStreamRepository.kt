package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen

/**
 * Adds bounded transport-exception retries to a provider quote stream.
 *
 * The wrapper never invents quotes and never retries ordinary result events:
 * provider Unavailable/Failure results remain visible to the monitor. Only an
 * upstream exception triggers a reconnect attempt. Cancellation is propagated.
 *
 * Create this wrapper once around a provider repository; each collection gets
 * its own retry sequence.
 */
class RetryingMarketDataStreamRepository(
    private val upstream: MarketDataStreamRepository,
    private val maxRetries: Long = 3L,
    private val initialDelayMillis: Long = 500L,
    private val maxDelayMillis: Long = 4_000L
) : MarketDataStreamRepository {

    init {
        require(maxRetries >= 0L) { "Maximum retries cannot be negative" }
        require(initialDelayMillis >= 0L) { "Initial retry delay cannot be negative" }
        require(maxDelayMillis >= initialDelayMillis) {
            "Maximum retry delay must be at least the initial delay"
        }
    }

    override fun observeQuotes(symbol: String): Flow<MarketDataResult<MarketQuote>> =
        flow {
            // Defer provider stream creation into collection so synchronous
            // setup exceptions are covered by the same bounded retry policy.
            upstream.observeQuotes(symbol).collect { emit(it) }
        }.retryWhen { cause, attempt ->
            if (cause is CancellationException || attempt >= maxRetries) {
                false
            } else {
                delay(backoffDelayMillis(attempt))
                true
            }
        }

    private fun backoffDelayMillis(attempt: Long): Long {
        var delayMillis = initialDelayMillis
        repeat(attempt.coerceAtMost(30L).toInt()) {
            delayMillis = if (delayMillis >= maxDelayMillis / 2L) {
                maxDelayMillis
            } else {
                (delayMillis * 2L).coerceAtMost(maxDelayMillis)
            }
        }
        return delayMillis.coerceAtMost(maxDelayMillis)
    }
}

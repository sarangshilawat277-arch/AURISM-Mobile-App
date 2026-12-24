package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Polls a permitted quote repository and exposes each real provider response
 * as a stream event. This is a polling adapter, not a tick/WebSocket feed.
 *
 * XAUS publishes indicative spot updates on an approximately 30-second cadence;
 * callers should not poll more frequently than the provider's documented cadence.
 * No quote or price is synthesized when a request fails.
 */
class PollingMarketDataStreamRepository(
    private val quoteRepository: MarketDataRepository,
    private val pollIntervalMillis: Long = 30_000L
) : MarketDataStreamRepository {

    init {
        require(pollIntervalMillis > 0L) { "Polling interval must be positive" }
    }

    override fun observeQuotes(symbol: String): Flow<MarketDataResult<MarketQuote>> = flow {
        require(symbol.isNotBlank()) { "Symbol is required" }
        while (true) {
            val result = try {
                quoteRepository.getQuote(symbol)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                MarketDataResult.Failure(
                    error.message ?: "Quote polling request failed"
                )
            }
            emit(result)
            delay(pollIntervalMillis)
        }
    }
}

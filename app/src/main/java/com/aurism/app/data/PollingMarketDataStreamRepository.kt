package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Polls a permitted quote repository and exposes each new provider response
 * as a stream event. This is a polling adapter, not a tick/WebSocket feed.
 *
 * Repeated cached snapshots with the same timestamp and values are suppressed.
 * Out-of-order or conflicting same-timestamp snapshots are surfaced as explicit
 * non-price states instead of being passed to the candle aggregator.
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
        var lastQuote: MarketQuote? = null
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

            when (result) {
                is MarketDataResult.Success -> {
                    val previous = lastQuote
                    when {
                        previous == null -> {
                            lastQuote = result.value
                            emit(result)
                        }
                        result.value.timestampMillis > previous.timestampMillis -> {
                            lastQuote = result.value
                            emit(result)
                        }
                        result.value.timestampMillis == previous.timestampMillis &&
                            result.value == previous -> {
                            // The provider may return the same edge-cached snapshot.
                            // Keep polling, but don't feed a duplicate candle update.
                        }
                        result.value.timestampMillis == previous.timestampMillis ->
                            emit(MarketDataResult.Failure(
                                "Provider changed quote values without advancing its timestamp"
                            ))
                        else -> emit(MarketDataResult.Unavailable(
                            "Provider quote timestamp moved backwards; waiting for a newer snapshot"
                        ))
                    }
                }
                is MarketDataResult.Unavailable -> emit(result)
                is MarketDataResult.Failure -> emit(result)
            }
            delay(pollIntervalMillis)
        }
    }
}

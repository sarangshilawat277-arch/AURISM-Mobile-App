package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Polls a permitted quote repository and exposes each provider response
 * as a stream event. This is a polling adapter, not a tick/WebSocket feed.
 *
 * Identical cached snapshots are forwarded as reachability heartbeats; the
 * candle pipeline recognises them without adding duplicate price updates.
 * Out-of-order or conflicting same-timestamp snapshots become explicit
 * non-price states. No quote or price is synthesized after a failure.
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
                        previous == null -> lastQuote = result.value
                        result.value.timestampMillis > previous.timestampMillis ->
                            lastQuote = result.value
                        result.value.timestampMillis == previous.timestampMillis &&
                            result.value != previous -> {
                            emit(MarketDataResult.Failure(
                                "Provider changed quote values without advancing its timestamp"
                            ))
                        }
                        result.value.timestampMillis < previous.timestampMillis -> {
                            emit(MarketDataResult.Unavailable(
                                "Provider quote timestamp moved backwards; waiting for a newer snapshot"
                            ))
                        }
                    }
                    if (
                        previous == null ||
                        result.value.timestampMillis >= previous.timestampMillis &&
                        (result.value.timestampMillis > previous.timestampMillis ||
                            result.value == previous)
                    ) {
                        // A repeated identical snapshot is a heartbeat, not a new candle update.
                        emit(result)
                    }
                }
                is MarketDataResult.Unavailable -> emit(result)
                is MarketDataResult.Failure -> emit(result)
            }
            delay(pollIntervalMillis)
        }
    }
}

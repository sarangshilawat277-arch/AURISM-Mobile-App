package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps a provider quote stream alive across normal closes, idle connections,
 * and transient transport exceptions.
 *
 * No prices are synthesized. Every provider event is forwarded unchanged;
 * disconnects become explicit Unavailable/Failure events before reconnecting.
 * Collection cancellation always stops the active connection and retry loop.
 */
class ResilientMarketDataStreamRepository(
    private val upstream: MarketDataStreamRepository,
    private val idleTimeoutMillis: Long = 60_000L,
    private val initialReconnectDelayMillis: Long = 1_000L,
    private val maxReconnectDelayMillis: Long = 15_000L
) : MarketDataStreamRepository {

    init {
        require(idleTimeoutMillis > 0L) { "Stream idle timeout must be positive" }
        require(initialReconnectDelayMillis > 0L) { "Reconnect delay must be positive" }
        require(maxReconnectDelayMillis >= initialReconnectDelayMillis) {
            "Maximum reconnect delay must be at least the initial delay"
        }
    }

    override fun observeQuotes(symbol: String): Flow<MarketDataResult<MarketQuote>> = flow {
        require(symbol.isNotBlank()) { "Symbol is required" }
        var reconnectDelay = initialReconnectDelayMillis

        while (true) {
            try {
                val completedNormally = withTimeoutOrNull(idleTimeoutMillis) {
                    upstream.observeQuotes(symbol).collect { event ->
                        emit(event)
                        if (event is MarketDataResult.Success) {
                            reconnectDelay = initialReconnectDelayMillis
                        }
                    }
                    true
                } ?: false

                if (completedNormally) {
                    emit(MarketDataResult.Unavailable("Quote stream ended; reconnecting"))
                } else {
                    emit(MarketDataResult.Unavailable(
                        "Quote stream inactive for ${formatTimeout(idleTimeoutMillis)}; reconnecting"
                    ))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                emit(MarketDataResult.Failure(
                    error.message ?: "Quote stream disconnected; reconnecting"
                ))
            }

            delay(reconnectDelay)
            reconnectDelay = if (reconnectDelay >= maxReconnectDelayMillis / 2L) {
                maxReconnectDelayMillis
            } else {
                (reconnectDelay * 2L).coerceAtMost(maxReconnectDelayMillis)
            }
        }
    }

    private fun formatTimeout(timeoutMillis: Long): String =
        if (timeoutMillis >= 1_000L && timeoutMillis % 1_000L == 0L) {
            "${timeoutMillis / 1_000L}s"
        } else {
            "${timeoutMillis}ms"
        }
}

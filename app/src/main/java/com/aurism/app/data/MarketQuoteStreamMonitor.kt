package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Connection state derived only from events emitted by a configured provider. */
enum class MarketQuoteStreamStatus {
    CONNECTED,
    UNAVAILABLE,
    ERROR,
    INVALID,
    STALE
}

data class MarketQuoteStreamState(
    val status: MarketQuoteStreamStatus,
    val quote: MarketQuote? = null,
    val message: String
)

/**
 * Validates every streamed quote before exposing it to presentation code.
 * A silent provider is detected by timing out each wait for the next event.
 */
class MarketQuoteStreamMonitor(
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val maxAgeMillis: Long = 60_000L,
    private val allowedFutureSkewMillis: Long = 5_000L,
    private val idleTimeoutMillis: Long = 90_000L
) {
    init {
        require(maxAgeMillis > 0L) { "Maximum quote age must be positive" }
        require(allowedFutureSkewMillis >= 0L) { "Future clock skew cannot be negative" }
        require(idleTimeoutMillis > 0L) { "Stream idle timeout must be positive" }
    }

    fun observe(
        repository: MarketDataStreamRepository,
        symbol: String
    ): Flow<MarketQuoteStreamState> {
        require(symbol.isNotBlank()) { "Symbol is required" }

        return flow {
            coroutineScope {
                val events = Channel<MarketDataResult<MarketQuote>>(Channel.RENDEZVOUS)
                val producer = launch {
                    try {
                        repository.observeQuotes(symbol).collect { events.send(it) }
                        events.close()
                    } catch (error: Throwable) {
                        events.close(error)
                    }
                }

                try {
                    while (true) {
                        val received = withTimeoutOrNull(idleTimeoutMillis) {
                            events.receiveCatching()
                        }

                        if (received == null) {
                            emit(
                                MarketQuoteStreamState(
                                    MarketQuoteStreamStatus.ERROR,
                                    message = "Quote stream inactive for ${formatTimeout(idleTimeoutMillis)}"
                                )
                            )
                            break
                        }

                        if (received.isClosed) {
                            val cause = received.exceptionOrNull()
                            if (cause != null) throw cause
                            emit(
                                MarketQuoteStreamState(
                                    MarketQuoteStreamStatus.UNAVAILABLE,
                                    message = "Quote stream ended"
                                )
                            )
                            break
                        }

                        emit(validateResult(received.getOrThrow(), symbol))
                    }
                } finally {
                    producer.cancel()
                }
            }
        }.catch { error ->
            if (error is CancellationException) {
                throw error
            }
            emit(
                MarketQuoteStreamState(
                    MarketQuoteStreamStatus.ERROR,
                    message = error.message ?: "Quote stream stopped unexpectedly"
                )
            )
        }
    }

    private fun validateResult(
        result: MarketDataResult<MarketQuote>,
        symbol: String
    ): MarketQuoteStreamState = when (result) {
        is MarketDataResult.Success -> {
            val quote = result.value
            val validationErrors = MarketDataValidator.validateQuote(quote)
            val freshnessErrors = MarketDataValidator.validateQuoteFreshness(
                quote = quote,
                nowMillis = nowMillis(),
                maxAgeMillis = maxAgeMillis,
                allowedFutureSkewMillis = allowedFutureSkewMillis
            )
            when {
                !quote.symbol.equals(symbol, ignoreCase = true) ->
                    MarketQuoteStreamState(
                        MarketQuoteStreamStatus.INVALID,
                        message = "Provider returned a different instrument"
                    )
                validationErrors.isNotEmpty() ->
                    MarketQuoteStreamState(
                        MarketQuoteStreamStatus.INVALID,
                        message = validationErrors.joinToString()
                    )
                freshnessErrors.isNotEmpty() ->
                    MarketQuoteStreamState(
                        MarketQuoteStreamStatus.STALE,
                        message = freshnessErrors.joinToString()
                    )
                else -> MarketQuoteStreamState(
                    MarketQuoteStreamStatus.CONNECTED,
                    quote = quote,
                    message = "Quote stream connected · ${quote.source}"
                )
            }
        }
        is MarketDataResult.Unavailable -> MarketQuoteStreamState(
            MarketQuoteStreamStatus.UNAVAILABLE,
            message = result.reason
        )
        is MarketDataResult.Failure -> MarketQuoteStreamState(
            MarketQuoteStreamStatus.ERROR,
            message = result.message
        )
    }

    private fun formatTimeout(timeoutMillis: Long): String =
        if (timeoutMillis >= 1_000L && timeoutMillis % 1_000L == 0L) {
            "${timeoutMillis / 1_000L}s"
        } else {
            "${timeoutMillis}ms"
        }
}

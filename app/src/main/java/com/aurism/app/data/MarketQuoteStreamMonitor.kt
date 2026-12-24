package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowPreview
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.timeout
import kotlin.time.Duration.Companion.milliseconds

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
 * Provider disconnects and malformed/stale quotes never become chart prices.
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

    @OptIn(FlowPreview::class)
    fun observe(
        repository: MarketDataStreamRepository,
        symbol: String
    ): Flow<MarketQuoteStreamState> {
        require(symbol.isNotBlank()) { "Symbol is required" }

        return repository.observeQuotes(symbol)
            .timeout(idleTimeoutMillis.milliseconds)
            .map { result ->
                when (result) {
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
            }
            .onCompletion { cause ->
                // A clean end is still a disconnect; never leave the UI showing a live feed.
                if (cause == null) {
                    emit(
                        MarketQuoteStreamState(
                            MarketQuoteStreamStatus.UNAVAILABLE,
                            message = "Quote stream ended"
                        )
                    )
                }
            }
            .catch { error ->
                if (error is TimeoutCancellationException) {
                    emit(
                        MarketQuoteStreamState(
                            MarketQuoteStreamStatus.ERROR,
                            message = "Quote stream inactive for ${if (idleTimeoutMillis >= 1_000L && idleTimeoutMillis % 1_000L == 0L) "${idleTimeoutMillis / 1_000L}s" else "${idleTimeoutMillis}ms"}"
                        )
                    )
                } else if (error is CancellationException) {
                    throw error
                } else emit(
                    MarketQuoteStreamState(
                        MarketQuoteStreamStatus.ERROR,
                        message = error.message ?: "Quote stream stopped unexpectedly"
                    )
                )
            }
    }
}

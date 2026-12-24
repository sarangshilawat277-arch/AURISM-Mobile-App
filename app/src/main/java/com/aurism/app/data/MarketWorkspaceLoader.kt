package com.aurism.app.data

import com.aurism.app.AnalysisAvailability
import com.aurism.app.IctAnalysisEngine
import com.aurism.app.IctAnalysisSnapshot
import com.aurism.app.analysisSnapshotValidationError
import kotlinx.coroutines.CancellationException

/**
 * Coordinates provider data, validation and ICT analysis for one chart refresh.
 *
 * Quote and candle availability are tracked independently: a temporary quote
 * outage does not discard a valid candle series, and invalid candles are never
 * forwarded to the chart renderer or analysis engine.
 */
enum class FeedConnectionStatus {
    CONNECTED,
    STALE,
    UNAVAILABLE,
    ERROR,
    INVALID,
    UNVERIFIED
}

data class MarketWorkspaceState(
    val symbol: String,
    val timeframe: String,
    val quote: MarketQuote? = null,
    val candles: List<Candle> = emptyList(),
    val analysis: IctAnalysisSnapshot? = null,
    val quoteStatus: String = "Quote not loaded",
    val chartStatus: String = "Chart data not loaded",
    val analysisStatus: String = "Analysis waiting for verified candles",
    val quoteConnectionStatus: FeedConnectionStatus = FeedConnectionStatus.UNAVAILABLE,
    val chartConnectionStatus: FeedConnectionStatus = FeedConnectionStatus.UNAVAILABLE
)

class MarketWorkspaceLoader(
    private val repository: MarketDataRepository,
    private val analysisEngine: IctAnalysisEngine,
    private val candleLimit: Int = 250,
    private val nowMillis: () -> Long = System::currentTimeMillis
) {
    init {
        require(candleLimit >= 30) { "At least 30 candles are required for the initial ICT analysis." }
    }

    suspend fun refresh(symbol: String, timeframe: String): MarketWorkspaceState {
        require(symbol.isNotBlank()) { "Symbol is required" }
        require(timeframe.isNotBlank()) { "Timeframe is required" }

        var state = MarketWorkspaceState(symbol = symbol, timeframe = timeframe)

        val quoteResult = try {
            repository.getQuote(symbol)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            MarketDataResult.Failure(error.message ?: "Unexpected quote provider error")
        }

        state = when (quoteResult) {
            is MarketDataResult.Success -> {
                val quote = quoteResult.value
                val errors = MarketDataValidator.validateQuote(quote)
                val freshnessErrors = MarketDataValidator.validateQuoteFreshness(quote, nowMillis())
                val allErrors = errors + freshnessErrors
                if (allErrors.isEmpty() && quote.symbol.equals(symbol, ignoreCase = true)) {
                    state.copy(
                        quote = quote,
                        quoteStatus = "Quote received · ${quote.source}",
                        quoteConnectionStatus = FeedConnectionStatus.CONNECTED
                    )
                } else {
                    state.copy(
                        quoteStatus = "Quote rejected · " +
                            (allErrors.ifEmpty { listOf("Provider returned a different instrument") }.joinToString()),
                        quoteConnectionStatus = if (freshnessErrors.isNotEmpty()) FeedConnectionStatus.STALE
                            else FeedConnectionStatus.INVALID
                    )
                }
            }
            is MarketDataResult.Unavailable -> state.copy(
                quoteStatus = "Quote unavailable · ${quoteResult.reason}",
                quoteConnectionStatus = FeedConnectionStatus.UNAVAILABLE
            )
            is MarketDataResult.Failure -> state.copy(
                quoteStatus = "Quote error · ${quoteResult.message}",
                quoteConnectionStatus = FeedConnectionStatus.ERROR
            )
        }

        val candleRequest = CandleRequest(symbol = symbol, timeframe = timeframe, limit = candleLimit)
        val candleResult = try {
            repository.getCandles(candleRequest)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            MarketDataResult.Failure(error.message ?: "Unexpected candle provider error")
        }

        return when (candleResult) {
            is MarketDataResult.Success -> {
                val candles = candleResult.value
                val errors = MarketDataValidator.validateCandles(candles)
                if (errors.isNotEmpty()) {
                    state.copy(
                        chartStatus = "Candles rejected · ${errors.first()}",
                        analysisStatus = "Analysis blocked · candle validation failed",
                        chartConnectionStatus = FeedConnectionStatus.INVALID
                    )
                } else if (candles.any { !it.isClosed }) {
                    val unconfirmedCount = candles.count { !it.isClosed }
                    state.copy(
                        // Unconfirmed provider OHLC may be displayed as a clearly
                        // labelled chart preview, but is never passed to ICT analysis.
                        candles = candles,
                        chartStatus = "Unconfirmed OHLC preview · $unconfirmedCount candle(s) lack provider close confirmation",
                        analysisStatus = "Analysis blocked · only provider-confirmed closed candles can be analysed",
                        chartConnectionStatus = FeedConnectionStatus.UNVERIFIED
                    )
                } else {
                    val analysisResult = try {
                        analysisEngine.analyse(symbol, timeframe, candles)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        MarketDataResult.Failure(error.message ?: "Unexpected ICT analysis error")
                    }
                    when (analysisResult) {
                        is MarketDataResult.Success -> {
                            val snapshot = analysisResult.value
                            val snapshotError = analysisSnapshotValidationError(
                                snapshot = snapshot,
                                requestedSymbol = symbol,
                                requestedTimeframe = timeframe,
                                verifiedCandles = candles,
                                nowEpochMillis = nowMillis()
                            )
                            if (snapshotError != null) {
                                state.copy(
                                    candles = candles,
                                    chartStatus = "Verified candles · ${candles.size} bars",
                                    analysisStatus = "Analysis rejected · $snapshotError",
                                    chartConnectionStatus = FeedConnectionStatus.CONNECTED
                                )
                            } else {
                                state.copy(
                                    candles = candles,
                                    analysis = snapshot,
                                    chartStatus = if (snapshot.availability == AnalysisAvailability.STALE_DATA)
                                        "Stale candles · ${candles.size} bars received"
                                    else "Verified candles · ${candles.size} bars",
                                    analysisStatus = "Analysis status · ${snapshot.availability}",
                                    chartConnectionStatus = if (snapshot.availability == AnalysisAvailability.STALE_DATA)
                                        FeedConnectionStatus.STALE
                                    else FeedConnectionStatus.CONNECTED
                                )
                            }
                        }
                        is MarketDataResult.Unavailable -> state.copy(
                            candles = candles,
                            chartStatus = "Verified candles · ${candles.size} bars",
                            analysisStatus = "Analysis unavailable · ${analysisResult.reason}",
                            chartConnectionStatus = FeedConnectionStatus.CONNECTED
                        )
                        is MarketDataResult.Failure -> state.copy(
                            candles = candles,
                            chartStatus = "Verified candles · ${candles.size} bars",
                            analysisStatus = "Analysis error · ${analysisResult.message}",
                            chartConnectionStatus = FeedConnectionStatus.CONNECTED
                        )
                    }
                }
            }
            is MarketDataResult.Unavailable -> state.copy(
                chartStatus = "Chart data unavailable · ${candleResult.reason}",
                analysisStatus = "Analysis waiting for verified candles",
                chartConnectionStatus = FeedConnectionStatus.UNAVAILABLE
            )
            is MarketDataResult.Failure -> state.copy(
                chartStatus = "Chart data error · ${candleResult.message}",
                analysisStatus = "Analysis waiting for verified candles",
                chartConnectionStatus = FeedConnectionStatus.ERROR
            )
        }
    }
}

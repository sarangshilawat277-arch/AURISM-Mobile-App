package com.aurism.app.data

import com.aurism.app.IctAnalysisEngine
import com.aurism.app.IctAnalysisSnapshot
import kotlinx.coroutines.CancellationException

/**
 * Coordinates provider data, validation and ICT analysis for one chart refresh.
 *
 * Quote and candle availability are tracked independently: a temporary quote
 * outage does not discard a valid candle series, and invalid candles are never
 * forwarded to the chart renderer or analysis engine.
 */
data class MarketWorkspaceState(
    val symbol: String,
    val timeframe: String,
    val quote: MarketQuote? = null,
    val candles: List<Candle> = emptyList(),
    val analysis: IctAnalysisSnapshot? = null,
    val quoteStatus: String = "Quote not loaded",
    val chartStatus: String = "Chart data not loaded",
    val analysisStatus: String = "Analysis waiting for verified candles"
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
                    state.copy(quote = quote, quoteStatus = "Quote received · ${quote.source}")
                } else {
                    state.copy(quoteStatus = "Quote rejected · " +
                        (allErrors.ifEmpty { listOf("Provider returned a different instrument") }.joinToString()))
                }
            }
            is MarketDataResult.Unavailable -> state.copy(quoteStatus = "Quote unavailable · ${quoteResult.reason}")
            is MarketDataResult.Failure -> state.copy(quoteStatus = "Quote error · ${quoteResult.message}")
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
                        analysisStatus = "Analysis blocked · candle validation failed"
                    )
                } else {
                    when (val analysisResult = analysisEngine.analyse(symbol, timeframe, candles)) {
                        is MarketDataResult.Success -> state.copy(
                            candles = candles,
                            analysis = analysisResult.value,
                            chartStatus = "Verified candles · ${candles.size} bars",
                            analysisStatus = "Analysis status · ${analysisResult.value.availability}"
                        )
                        is MarketDataResult.Unavailable -> state.copy(
                            candles = candles,
                            chartStatus = "Verified candles · ${candles.size} bars",
                            analysisStatus = "Analysis unavailable · ${analysisResult.reason}"
                        )
                        is MarketDataResult.Failure -> state.copy(
                            candles = candles,
                            chartStatus = "Verified candles · ${candles.size} bars",
                            analysisStatus = "Analysis error · ${analysisResult.message}"
                        )
                    }
                }
            }
            is MarketDataResult.Unavailable -> state.copy(
                chartStatus = "Chart data unavailable · ${candleResult.reason}",
                analysisStatus = "Analysis waiting for verified candles"
            )
            is MarketDataResult.Failure -> state.copy(
                chartStatus = "Chart data error · ${candleResult.message}",
                analysisStatus = "Analysis waiting for verified candles"
            )
        }
    }
}

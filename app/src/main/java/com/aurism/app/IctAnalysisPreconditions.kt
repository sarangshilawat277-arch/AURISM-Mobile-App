package com.aurism.app

import com.aurism.app.data.Candle
import com.aurism.app.data.MarketDataValidator

/**
 * Explicit readiness result for the ICT layer.
 *
 * A READY result only means the input series passed basic data-quality and
 * freshness gates. It is not a market-direction assessment or trade signal.
 */
data class IctAnalysisReadiness(
    val availability: AnalysisAvailability,
    val candleCount: Int,
    val notes: List<String>
) {
    val canAnalyse: Boolean
        get() = availability == AnalysisAvailability.READY
}

object IctAnalysisPreconditions {

    fun evaluate(
        symbol: String,
        timeframe: String,
        candles: List<Candle>,
        nowEpochMillis: Long,
        maximumDataAgeMillis: Long,
        minimumCandles: Int = 30
    ): IctAnalysisReadiness {
        val inputIssues = buildList {
            if (symbol.isBlank()) add("Market symbol is missing")
            if (timeframe.isBlank()) add("Timeframe is missing")
            if (nowEpochMillis <= 0L) add("Evaluation time is invalid")
            if (maximumDataAgeMillis <= 0L) add("Maximum data age must be positive")
            if (minimumCandles <= 0) add("Minimum candle count must be positive")
        }
        if (inputIssues.isNotEmpty()) {
            return IctAnalysisReadiness(
                AnalysisAvailability.INSUFFICIENT_DATA,
                candles.size,
                inputIssues
            )
        }

        if (candles.size < minimumCandles) {
            return IctAnalysisReadiness(
                AnalysisAvailability.INSUFFICIENT_DATA,
                candles.size,
                listOf("Need at least $minimumCandles candles; received ${candles.size}")
            )
        }

        val candleIssues = MarketDataValidator.validateCandles(candles)
        if (candleIssues.isNotEmpty()) {
            return IctAnalysisReadiness(
                AnalysisAvailability.SOURCE_UNAVAILABLE,
                candles.size,
                candleIssues
            )
        }

        // The analysis engine uses the full supplied history for swing points,
        // directional bias and displacement baselines. A forming candle anywhere
        // in that series could contaminate those calculations, even if the newest
        // candle is closed. Require a fully confirmed input series.
        val formingIndex = candles.indexOfFirst { !it.isClosed }
        if (formingIndex >= 0) {
            return IctAnalysisReadiness(
                AnalysisAvailability.SOURCE_UNAVAILABLE,
                candles.size,
                listOf("Candle $formingIndex is still forming; analysis requires confirmed closed-candle history")
            )
        }

        val latestTimestamp = candles.last().timestampMillis
        if (latestTimestamp > nowEpochMillis) {
            return IctAnalysisReadiness(
                AnalysisAvailability.SOURCE_UNAVAILABLE,
                candles.size,
                listOf("Latest candle timestamp is in the future")
            )
        }

        val dataAge = nowEpochMillis - latestTimestamp
        if (dataAge > maximumDataAgeMillis) {
            return IctAnalysisReadiness(
                AnalysisAvailability.STALE_DATA,
                candles.size,
                listOf("Market candles are stale for the configured freshness limit")
            )
        }

        return IctAnalysisReadiness(
            AnalysisAvailability.READY,
            candles.size,
            listOf("Input checks passed; no ICT event has been inferred")
        )
    }
}

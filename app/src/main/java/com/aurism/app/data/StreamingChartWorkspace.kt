package com.aurism.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Presentation boundary between the streaming candle history and chart/analysis consumers.
 *
 * The chart may display the current forming candle, while analysis receives only
 * provider-confirmed closed candles. One instance must be created per symbol/timeframe
 * stream collector because its history is stateful.
 */
data class StreamingChartWorkspaceSnapshot(
    val status: MarketQuoteStreamStatus,
    val chartCandles: List<Candle>,
    val analysisCandles: List<Candle>,
    val formingCandle: Candle?,
    val message: String
)

class StreamingChartWorkspace(
    private val history: StreamingCandleHistory = StreamingCandleHistory()
) {
    fun observe(states: Flow<StreamingCandlePipelineState>): Flow<StreamingChartWorkspaceSnapshot> =
        history.observe(states).map { snapshot ->
            StreamingChartWorkspaceSnapshot(
                status = snapshot.status,
                chartCandles = snapshot.chartCandles,
                analysisCandles = snapshot.closedCandles,
                formingCandle = snapshot.formingCandle,
                message = snapshot.message
            )
        }

    fun snapshot(): StreamingChartWorkspaceSnapshot {
        val snapshot = history.snapshot()
        return StreamingChartWorkspaceSnapshot(
            status = snapshot.status,
            chartCandles = snapshot.chartCandles,
            analysisCandles = snapshot.closedCandles,
            formingCandle = snapshot.formingCandle,
            message = snapshot.message
        )
    }

    fun reset() = history.reset()
}

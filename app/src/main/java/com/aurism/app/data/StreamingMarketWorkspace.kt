package com.aurism.app.data

import kotlinx.coroutines.flow.Flow

/**
 * Complete provider-to-presentation streaming boundary for one symbol/timeframe.
 *
 * This composes quote validation, candle aggregation and bounded chart history.
 * Create one instance per active symbol/timeframe collector. It deliberately
 * does not own a coroutine scope or decide when a screen should connect.
 */
class StreamingMarketWorkspace(
    private val pipeline: StreamingCandlePipeline = StreamingCandlePipeline(),
    private val chartWorkspace: StreamingChartWorkspace = StreamingChartWorkspace()
) {
    fun observe(
        repository: MarketDataStreamRepository,
        symbol: String,
        timeframe: String
    ): Flow<StreamingChartWorkspaceSnapshot> =
        chartWorkspace.observe(pipeline.observe(repository, symbol, timeframe))

    fun snapshot(): StreamingChartWorkspaceSnapshot = chartWorkspace.snapshot()

    fun reset() = chartWorkspace.reset()
}

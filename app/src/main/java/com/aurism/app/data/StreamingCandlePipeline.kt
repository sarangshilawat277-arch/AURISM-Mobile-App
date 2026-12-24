package com.aurism.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Validates streamed quotes before building one timeframe's forming/completed candles. */
data class StreamingCandlePipelineState(
    val status: MarketQuoteStreamStatus,
    val completedCandles: List<Candle> = emptyList(),
    val currentCandle: Candle? = null,
    val message: String
)

class StreamingCandlePipeline(
    private val monitor: MarketQuoteStreamMonitor = MarketQuoteStreamMonitor()
) {
    fun observe(
        repository: MarketDataStreamRepository,
        symbol: String,
        timeframe: String
    ): Flow<StreamingCandlePipelineState> {
        val aggregator = QuoteCandleAggregator(symbol, timeframe)
        return monitor.observe(repository, symbol).map { streamState ->
            val quote = streamState.quote
            if (streamState.status != MarketQuoteStreamStatus.CONNECTED || quote == null) {
                StreamingCandlePipelineState(
                    status = streamState.status,
                    currentCandle = aggregator.currentCandle(),
                    message = streamState.message
                )
            } else {
                val update = aggregator.accept(quote)
                if (!update.accepted) {
                    StreamingCandlePipelineState(
                        status = MarketQuoteStreamStatus.INVALID,
                        currentCandle = update.currentCandle,
                        message = update.rejectionReason ?: "Quote rejected by candle aggregator"
                    )
                } else {
                    StreamingCandlePipelineState(
                        status = MarketQuoteStreamStatus.CONNECTED,
                        completedCandles = update.completedCandles,
                        currentCandle = update.currentCandle,
                        message = "Validated quote · ${quote.source}"
                    )
                }
            }
        }
    }
}

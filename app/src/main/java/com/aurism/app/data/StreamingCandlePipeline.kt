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
        var lastAcceptedQuote: MarketQuote? = null
        return monitor.observe(repository, symbol).map { streamState ->
            val quote = streamState.quote
            if (streamState.status != MarketQuoteStreamStatus.CONNECTED || quote == null) {
                StreamingCandlePipelineState(
                    status = streamState.status,
                    currentCandle = aggregator.currentCandle(),
                    message = streamState.message
                )
            } else {
                val previous = lastAcceptedQuote
                if (previous != null &&
                    quote.timestampMillis == previous.timestampMillis &&
                    quote == previous
                ) {
                    // The provider answered this poll, but its cached snapshot has not changed.
                    // Keep feed health connected without sending the duplicate to the aggregator.
                    StreamingCandlePipelineState(
                        status = MarketQuoteStreamStatus.CONNECTED,
                        currentCandle = aggregator.currentCandle(),
                        message = "Provider reachable · no newer snapshot · ${quote.source}"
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
                        lastAcceptedQuote = quote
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
}

package com.aurism.app.data

/**
 * Repository decorator that derives 4H candles from provider-confirmed 1H
 * candles while delegating all other timeframes unchanged.
 *
 * The upstream repository must return candles in chronological order with
 * close timestamps and explicit closed-candle status.
 */
class FourHourAggregatingMarketDataRepository(
    private val delegate: MarketDataRepository
) : MarketDataRepository {

    override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
        delegate.getQuote(symbol)

    override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
        if (!request.timeframe.equals("4H", ignoreCase = true)) {
            return delegate.getCandles(request)
        }
        if (request.limit <= 0 || request.limit > Int.MAX_VALUE / 4) {
            return MarketDataResult.Failure("Invalid 4H candle limit")
        }

        return when (val hourly = delegate.getCandles(
            request.copy(timeframe = "1H", limit = request.limit * 4)
        )) {
            is MarketDataResult.Success -> {
                val aggregated = try {
                    FourHourCandleAggregator.aggregate(hourly.value)
                } catch (error: IllegalArgumentException) {
                    return MarketDataResult.Failure(
                        error.message ?: "Hourly candles cannot be aggregated"
                    )
                }
                val candles = aggregated.candles.takeLast(request.limit)
                if (candles.isEmpty()) {
                    MarketDataResult.Unavailable(
                        "No complete, closed 4H candles are available from the hourly history"
                    )
                } else {
                    MarketDataResult.Success(candles)
                }
            }
            is MarketDataResult.Unavailable -> hourly
            is MarketDataResult.Failure -> hourly
        }
    }
}

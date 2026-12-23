package com.aurism.app.data

/**
 * Explicit no-provider adapter used until a licensed market-data source is
 * configured. It never fabricates prices or candles.
 */
class UnavailableMarketDataRepository : MarketDataRepository {
    override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
        MarketDataResult.Unavailable("No permitted XAUUSD quote provider is configured")

    override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
        MarketDataResult.Unavailable("No permitted candle-history provider is configured")
}

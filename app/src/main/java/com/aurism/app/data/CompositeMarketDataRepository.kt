package com.aurism.app.data

/**
 * Combines independently permitted quote and candle sources.
 *
 * This keeps a quote-only reference provider from being treated as a
 * candlestick provider. Each result retains the originating adapter's
 * availability and failure semantics; no data is synthesized or substituted.
 */
class CompositeMarketDataRepository(
    private val quoteRepository: MarketDataRepository,
    private val candleRepository: MarketDataRepository
) : MarketDataRepository {
    override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
        quoteRepository.getQuote(symbol)

    override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
        candleRepository.getCandles(request)
}

package com.aurism.app.data

/**
 * Provider-neutral market data contracts for AURISM.
 *
 * Implementations must use a market-data source whose API terms permit
 * the intended use and redistribution. These models contain no sample prices.
 */
data class MarketQuote(
    val symbol: String,
    val bid: Double?,
    val ask: Double?,
    val last: Double?,
    val timestampMillis: Long,
    val source: String
)

data class Candle(
    val timestampMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double? = null,
    /** True only after the provider confirms this candle interval has closed. */
    val isClosed: Boolean = false
)

data class CandleRequest(
    val symbol: String,
    val timeframe: String,
    val limit: Int
)

sealed interface MarketDataResult<out T> {
    data class Success<T>(val value: T) : MarketDataResult<T>
    data class Unavailable(val reason: String) : MarketDataResult<Nothing>
    data class Failure(val message: String) : MarketDataResult<Nothing>
}

/**
 * Data boundary used by chart and ICT-analysis layers.
 * A concrete provider is intentionally not selected yet.
 */
interface MarketDataRepository {
    suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote>
    suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>>
}


/**
 * Optional streaming extension for providers that offer live quote updates.
 * Implementations must emit provider timestamps and surface disconnects as
 * Unavailable/Failure results; they must never synthesize replacement prices.
 */
interface MarketDataStreamRepository {
    fun observeQuotes(symbol: String): kotlinx.coroutines.flow.Flow<MarketDataResult<MarketQuote>>
}

package com.aurism.app

/**
 * Provider-neutral market data contracts.
 *
 * These types deliberately contain no sample prices. A real provider adapter
 * must supply validated market data before the UI can display it.
 */
data class MarketQuote(
    val symbol: String,
    val bid: Double?,
    val ask: Double?,
    val last: Double?,
    val timestampEpochMillis: Long,
    val source: String
)

data class MarketCandle(
    val symbol: String,
    val timeframe: String,
    val openTimeEpochMillis: Long,
    val closeTimeEpochMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double? = null
)

sealed interface MarketDataResult<out T> {
    data class Success<T>(val data: T) : MarketDataResult<T>
    data class Unavailable(val reason: String) : MarketDataResult<Nothing>
    data class Failure(val message: String) : MarketDataResult<Nothing>
}

interface MarketDataRepository {
    suspend fun getLatestQuote(symbol: String): MarketDataResult<MarketQuote>
    suspend fun getCandles(
        symbol: String,
        timeframe: String,
        limit: Int
    ): MarketDataResult<List<MarketCandle>>
}

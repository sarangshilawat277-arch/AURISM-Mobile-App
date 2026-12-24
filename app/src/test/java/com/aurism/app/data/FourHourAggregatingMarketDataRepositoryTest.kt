package com.aurism.app.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FourHourAggregatingMarketDataRepositoryTest {
    private val hour = 60L * 60L * 1_000L

    @Test
    fun requestsFourTimesAsManyHourlyCandlesAndReturnsAggregatedFourHourCandles() = runBlocking {
        var received: CandleRequest? = null
        val hourly = (1L..8L).map { index ->
            Candle(
                timestampMillis = index * hour,
                open = 100.0 + index,
                high = 110.0 + index,
                low = 90.0 + index,
                close = 105.0 + index,
                isClosed = true
            )
        }
        val delegate = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String) =
                MarketDataResult.Unavailable("not used")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
                received = request
                return MarketDataResult.Success(hourly)
            }
        }

        val result = FourHourAggregatingMarketDataRepository(delegate)
            .getCandles(CandleRequest("XAUUSD", "4H", 2))

        assertEquals(CandleRequest("XAUUSD", "1H", 8), received)
        assertTrue(result is MarketDataResult.Success)
        val candles = (result as MarketDataResult.Success).value
        assertEquals(2, candles.size)
        assertEquals(4 * hour, candles[0].timestampMillis)
        assertEquals(8 * hour, candles[1].timestampMillis)
    }

    @Test
    fun passesNonFourHourRequestsThroughUnchanged() = runBlocking {
        var received: CandleRequest? = null
        val delegate = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String) =
                MarketDataResult.Unavailable("not used")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
                received = request
                return MarketDataResult.Success(
                    listOf(Candle(hour, 100.0, 101.0, 99.0, 100.5, isClosed = true))
                )
            }
        }
        val request = CandleRequest("XAUUSD", "1H", 30)

        FourHourAggregatingMarketDataRepository(delegate).getCandles(request)

        assertEquals(request, received)
    }
}

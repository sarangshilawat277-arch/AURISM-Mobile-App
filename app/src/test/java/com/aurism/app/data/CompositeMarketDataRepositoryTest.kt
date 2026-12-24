package com.aurism.app.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositeMarketDataRepositoryTest {
    @Test
    fun quoteAndCandlesAreReadOnlyDelegatedToTheirOwnSources() = runBlocking {
        var quoteSymbol: String? = null
        var candleRequest: CandleRequest? = null
        val quote = MarketQuote(
            symbol = "XAUUSD",
            bid = null,
            ask = null,
            last = 2000.0,
            timestampMillis = 1_700_000_000_000L,
            source = "indicative reference fixture"
        )
        val quoteSource = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> {
                quoteSymbol = symbol
                return MarketDataResult.Success(quote)
            }

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
                throw AssertionError("Quote source must not receive candle requests")
            }
        }
        val candleSource = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> {
                throw AssertionError("Candle source must not receive quote requests")
            }

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
                candleRequest = request
                return MarketDataResult.Unavailable("No permitted candle feed configured")
            }
        }

        val repository = CompositeMarketDataRepository(quoteSource, candleSource)
        val quoteResult = repository.getQuote("XAUUSD")
        val candleResult = repository.getCandles(CandleRequest("XAUUSD", "15m", 100))

        assertEquals("XAUUSD", quoteSymbol)
        assertEquals(CandleRequest("XAUUSD", "15m", 100), candleRequest)
        assertEquals(MarketDataResult.Success(quote), quoteResult)
        assertTrue(candleResult is MarketDataResult.Unavailable)
    }

    @Test
    fun candleProviderFailureIsNotReplacedByQuoteProviderData() = runBlocking {
        val quoteSource = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String) =
                MarketDataResult.Success(
                    MarketQuote(symbol, null, null, 2000.0, 1_700_000_000_000L, "reference")
                )
            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                throw AssertionError("Wrong adapter")
        }
        val candleSource = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                throw AssertionError("Wrong adapter")
            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Failure("Candle source failed")
        }

        val result = CompositeMarketDataRepository(quoteSource, candleSource)
            .getCandles(CandleRequest("XAUUSD", "1H", 50))

        assertEquals(MarketDataResult.Failure("Candle source failed"), result)
    }
}

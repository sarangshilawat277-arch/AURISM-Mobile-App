package com.aurism.app.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class XausMarketDataRepositoryTest {

    @Test
    fun rejectsUnsupportedSymbolsWithoutRequestingAQuote() = runBlocking {
        val result = XausMarketDataRepository().getQuote("EURUSD")
        assertTrue(result is MarketDataResult.Unavailable)
    }

    @Test
    fun doesNotExposeCandlesUntilProviderTimestampAndCloseRulesAreConfirmed() = runBlocking {
        val result = XausMarketDataRepository().getCandles(
            CandleRequest(symbol = "XAUUSD", timeframe = "1H", limit = 100)
        )
        assertTrue(result is MarketDataResult.Unavailable)
    }
}

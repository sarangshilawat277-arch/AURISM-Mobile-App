package com.aurism.app.data

import com.aurism.app.IctAnalysisEngine
import com.aurism.app.IctAnalysisSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarketWorkspaceLoaderTest {

    @Test
    fun unavailableProviderKeepsChartEmptyAndDoesNotCreateAnalysis() = runBlocking {
        var analysisCalls = 0
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> {
                analysisCalls++
                throw AssertionError("Analysis must not run without candles")
            }
        }

        val loader = MarketWorkspaceLoader(
            repository = UnavailableMarketDataRepository(),
            analysisEngine = engine
        )

        val state = loader.refresh("XAUUSD", "15m")

        assertEquals("XAUUSD", state.symbol)
        assertEquals("15m", state.timeframe)
        assertNull(state.quote)
        assertEquals(emptyList<Candle>(), state.candles)
        assertNull(state.analysis)
        assertEquals(0, analysisCalls)
        org.junit.Assert.assertTrue(state.chartStatus.contains("unavailable"))
        org.junit.Assert.assertTrue(state.quoteStatus.contains("unavailable"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun loaderRejectsCandleLimitBelowAnalysisMinimum() {
        MarketWorkspaceLoader(
            repository = UnavailableMarketDataRepository(),
            analysisEngine = object : IctAnalysisEngine {
                override suspend fun analyse(
                    symbol: String,
                    timeframe: String,
                    candles: List<Candle>
                ): MarketDataResult<IctAnalysisSnapshot> =
                    MarketDataResult.Unavailable("Not used")
            },
            candleLimit = 29
        )
    }
}

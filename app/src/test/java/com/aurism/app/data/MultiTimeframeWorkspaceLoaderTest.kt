package com.aurism.app.data

import com.aurism.app.IctAnalysisEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiTimeframeWorkspaceLoaderTest {

    @Test
    fun keepsEachTimeframeWorkspaceSeparate() = runBlocking {
        val requested = mutableListOf<String>()
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("Fixture has no quote")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
                requested += request.timeframe
                return MarketDataResult.Unavailable("Fixture has no candles")
            }
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<com.aurism.app.IctAnalysisSnapshot> =
                error("Analysis must not run without candles")
        }
        val loader = MultiTimeframeWorkspaceLoader(MarketWorkspaceLoader(repository, engine))

        val state = loader.refreshAll("XAUUSD", listOf("1m", "5m", "15m", "1H", "4H", "1D"))

        assertEquals("XAUUSD", state.symbol)
        assertEquals(listOf("1m", "5m", "15m", "1H", "4H", "1D"), requested)
        assertEquals(requested.toSet(), state.workspaces.keys)
        requested.forEach { timeframe ->
            assertEquals(timeframe, state.workspaceFor(timeframe)?.timeframe)
            assertTrue(state.workspaceFor(timeframe)!!.chartStatus.contains("unavailable"))
            assertNull(state.workspaceFor(timeframe)!!.analysis)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateTimeframes() = runBlocking {
        val loader = MultiTimeframeWorkspaceLoader(
            MarketWorkspaceLoader(UnavailableMarketDataRepository(), object : IctAnalysisEngine {
                override suspend fun analyse(
                    symbol: String,
                    timeframe: String,
                    candles: List<Candle>
                ): MarketDataResult<com.aurism.app.IctAnalysisSnapshot> =
                    MarketDataResult.Unavailable("Not used")
            })
        )
        loader.refreshAll("XAUUSD", listOf("15m", "15m"))
    }
}

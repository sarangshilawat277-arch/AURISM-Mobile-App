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
    fun rejectsDuplicateTimeframes() {
        runBlocking {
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

    @Test
    fun refreshOneRetainsOtherTimeframesForSameSymbol() = runBlocking {
        val requested = mutableListOf<String>()
        val repository = unavailableRepository(requested)
        val loader = MultiTimeframeWorkspaceLoader(
            MarketWorkspaceLoader(repository, unavailableAnalysisEngine())
        )

        val first = loader.refreshOne("XAUUSD", "5m")
        val second = loader.refreshOne("XAUUSD", "15m", first)

        assertEquals(setOf("5m", "15m"), second.workspaces.keys)
        assertEquals(listOf("5m", "15m"), requested)
        assertEquals("5m", second.workspaceFor("5m")?.timeframe)
        assertEquals("15m", second.workspaceFor("15m")?.timeframe)
    }

    @Test
    fun mergingLateTimeframeResultPreservesOtherCachedWorkspaces() = runBlocking {
        val requested = mutableListOf<String>()
        val loader = MultiTimeframeWorkspaceLoader(
            MarketWorkspaceLoader(unavailableRepository(requested), unavailableAnalysisEngine())
        )

        val cachedFiveMinute = loader.refreshOne("XAUUSD", "5m")
        // This result represents a request started earlier from an empty snapshot.
        val lateFifteenMinuteResult = loader.refreshOne("XAUUSD", "15m")
        val merged = cachedFiveMinute.withWorkspace(
            "15m",
            lateFifteenMinuteResult.workspaceFor("15m")!!
        )

        assertEquals(setOf("5m", "15m"), merged.workspaces.keys)
        assertEquals("5m", merged.workspaceFor("5m")?.timeframe)
        assertEquals("15m", merged.workspaceFor("15m")?.timeframe)
    }

    @Test
    fun mergeRejectsWorkspaceFromDifferentSymbol() {
        val state = MultiTimeframeWorkspaceState("XAUUSD", emptyMap())
        val foreign = MarketWorkspaceState(symbol = "EURUSD", timeframe = "15m")

        try {
            state.withWorkspace("15m", foreign)
            throw AssertionError("Expected mismatched symbol to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: workspaces for different instruments must never mix.
        }
    }

    @Test
    fun mergeRejectsWorkspaceForDifferentTimeframe() {
        val state = MultiTimeframeWorkspaceState("XAUUSD", emptyMap())
        val wrongTimeframe = MarketWorkspaceState(symbol = "XAUUSD", timeframe = "5m")

        try {
            state.withWorkspace("15m", wrongTimeframe)
            throw AssertionError("Expected mismatched timeframe to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: every cache entry must match its timeframe key.
        }
    }

    @Test
    fun refreshOneClearsPreviousSymbolWorkspaces() = runBlocking {
        val requested = mutableListOf<String>()
        val loader = MultiTimeframeWorkspaceLoader(
            MarketWorkspaceLoader(unavailableRepository(requested), unavailableAnalysisEngine())
        )

        val gold = loader.refreshOne("XAUUSD", "4H")
        val otherSymbol = loader.refreshOne("EURUSD", "1H", gold)

        assertEquals("EURUSD", otherSymbol.symbol)
        assertEquals(setOf("1H"), otherSymbol.workspaces.keys)
        assertNull(otherSymbol.workspaceFor("4H"))
    }

    private fun unavailableRepository(requested: MutableList<String>) =
        object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("Fixture has no quote")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
                requested += request.timeframe
                return MarketDataResult.Unavailable("Fixture has no candles")
            }
        }

    private fun unavailableAnalysisEngine() = object : IctAnalysisEngine {
        override suspend fun analyse(
            symbol: String,
            timeframe: String,
            candles: List<Candle>
        ): MarketDataResult<com.aurism.app.IctAnalysisSnapshot> =
            error("Analysis must not run without verified candles")
    }

}

package com.aurism.app.data

import com.aurism.app.AnalysisAvailability
import com.aurism.app.IctAnalysisEngine
import com.aurism.app.IctAnalysisSnapshot
import com.aurism.app.MarketDirection
import com.aurism.app.StructureEvent
import com.aurism.app.StructureEventType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertTrue(state.chartStatus.contains("unavailable"))
        assertTrue(state.quoteStatus.contains("unavailable"))
        assertEquals(FeedConnectionStatus.UNAVAILABLE, state.quoteConnectionStatus)
        assertEquals(FeedConnectionStatus.UNAVAILABLE, state.chartConnectionStatus)
    }

    @Test
    fun validCandlesArePassedToEngineAndReturnedForChart() = runBlocking {
        val candles = validCandles()
        var receivedCandles: List<Candle>? = null
        val snapshot = IctAnalysisSnapshot(
            symbol = "XAUUSD",
            timeframe = "15m",
            availability = AnalysisAvailability.READY,
            structureEvents = emptyList(),
            liquidityReferences = emptyList(),
            evaluatedAtEpochMillis = candles.last().timestampMillis
        )
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Success(
                    MarketQuote(symbol, 2000.0, 2000.5, 2000.25, candles.last().timestampMillis, "test-fixture")
                )

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
                assertEquals("XAUUSD", request.symbol)
                assertEquals("15m", request.timeframe)
                assertEquals(250, request.limit)
                return MarketDataResult.Success(candles)
            }
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> {
                receivedCandles = candles
                return MarketDataResult.Success(snapshot)
            }
        }

        val state = MarketWorkspaceLoader(repository, engine, nowMillis = { candles.last().timestampMillis }).refresh("XAUUSD", "15m")

        assertEquals(candles, receivedCandles)
        assertEquals(candles, state.candles)
        assertNotNull(state.quote)
        assertEquals(snapshot, state.analysis)
        assertTrue(state.chartStatus.contains("Verified candles"))
        assertTrue(state.analysisStatus.contains("READY"))
        assertEquals(FeedConnectionStatus.CONNECTED, state.quoteConnectionStatus)
        assertEquals(FeedConnectionStatus.CONNECTED, state.chartConnectionStatus)
    }

    @Test
    fun thrownAnalysisEngineErrorBecomesVisibleStatusWithoutLosingCandles() = runBlocking {
        val candles = validCandles()
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> {
                throw IllegalStateException("ICT engine calculation failed")
            }
        }

        val state = MarketWorkspaceLoader(repository, engine).refresh("XAUUSD", "15m")

        assertEquals(candles, state.candles)
        assertNull(state.analysis)
        assertTrue(state.analysisStatus.contains("ICT engine calculation failed"))
        assertEquals(FeedConnectionStatus.CONNECTED, state.chartConnectionStatus)
    }

    @Test
    fun analysisCancellationIsPropagatedToCaller() = runBlocking {
        val candles = validCandles()
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> {
                throw CancellationException("Analysis cancelled")
            }
        }

        var cancellationPropagated = false
        try {
            MarketWorkspaceLoader(repository, engine).refresh("XAUUSD", "15m")
        } catch (_: CancellationException) {
            cancellationPropagated = true
        }

        assertTrue(cancellationPropagated)
    }

    @Test
    fun staleAnalysisSnapshotMarksChartFeedAsStale() = runBlocking {
        val candles = validCandles()
        val staleSnapshot = IctAnalysisSnapshot(
            symbol = "XAUUSD",
            timeframe = "15m",
            availability = AnalysisAvailability.STALE_DATA,
            structureEvents = emptyList(),
            liquidityReferences = emptyList(),
            evaluatedAtEpochMillis = 1_700_000_000_000L,
            notes = listOf("Candles are stale")
        )
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> =
                MarketDataResult.Success(staleSnapshot)
        }

        val state = MarketWorkspaceLoader(repository, engine).refresh("XAUUSD", "15m")

        assertEquals(candles, state.candles)
        assertEquals(staleSnapshot, state.analysis)
        assertTrue(state.chartStatus.contains("Stale candles"))
        assertEquals(FeedConnectionStatus.STALE, state.chartConnectionStatus)
    }

    @Test
    fun invalidCandlesAreNotPassedToChartOrAnalysis() = runBlocking {
        val malformed = validCandles().toMutableList().also {
            it[12] = it[12].copy(high = it[12].low - 1.0)
        }
        var analysisCalls = 0
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("Quote fixture unavailable")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(malformed)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> {
                analysisCalls++
                return MarketDataResult.Unavailable("Should not be called")
            }
        }

        val state = MarketWorkspaceLoader(repository, engine).refresh("XAUUSD", "15m")

        assertEquals(emptyList<Candle>(), state.candles)
        assertNull(state.analysis)
        assertEquals(0, analysisCalls)
        assertTrue(state.chartStatus.contains("rejected"))
        assertTrue(state.analysisStatus.contains("blocked"))
        assertEquals(FeedConnectionStatus.INVALID, state.chartConnectionStatus)
    }

    @Test
    fun quoteForDifferentInstrumentIsRejectedWithoutDiscardingCandles() = runBlocking {
        val candles = validCandles()
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Success(
                    MarketQuote("EURUSD", 1.08, 1.081, 1.0805, candles.last().timestampMillis, "test-fixture")
                )

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> =
                MarketDataResult.Unavailable("Analysis fixture")
        }

        val state = MarketWorkspaceLoader(
            repository = repository,
            analysisEngine = engine,
            nowMillis = { candles.last().timestampMillis }
        ).refresh("XAUUSD", "15m")

        assertNull(state.quote)
        assertTrue(state.quoteStatus.contains("different instrument"))
        assertEquals(FeedConnectionStatus.INVALID, state.quoteConnectionStatus)
        assertEquals(candles, state.candles)
        assertEquals(FeedConnectionStatus.CONNECTED, state.chartConnectionStatus)
    }

    @Test
    fun staleQuoteIsRejectedWithoutDiscardingValidCandles() = runBlocking {
        val candles = validCandles()
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Success(
                    MarketQuote(symbol, 2000.0, 2000.5, 2000.25, 1_000L, "test-fixture")
                )

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> =
                MarketDataResult.Unavailable("Analysis fixture")
        }

        val state = MarketWorkspaceLoader(
            repository = repository,
            analysisEngine = engine,
            nowMillis = { 1_700_000_000_000L }
        ).refresh("XAUUSD", "15m")

        assertNull(state.quote)
        assertTrue(state.quoteStatus.contains("Quote is stale"))
        assertEquals(candles, state.candles)
        assertTrue(state.chartStatus.contains("Verified candles"))
        assertEquals(FeedConnectionStatus.STALE, state.quoteConnectionStatus)
        assertEquals(FeedConnectionStatus.CONNECTED, state.chartConnectionStatus)
    }

    @Test
    fun thrownQuoteProviderErrorDoesNotBlockCandleLoading() = runBlocking {
        val candles = validCandles()
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> {
                throw IllegalStateException("Quote endpoint timed out")
            }

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> =
                MarketDataResult.Unavailable("Analysis fixture")
        }

        val state = MarketWorkspaceLoader(repository, engine).refresh("XAUUSD", "15m")

        assertNull(state.quote)
        assertTrue(state.quoteStatus.contains("Quote endpoint timed out"))
        assertEquals(candles, state.candles)
        assertTrue(state.chartStatus.contains("Verified candles"))
        assertEquals(FeedConnectionStatus.ERROR, state.quoteConnectionStatus)
        assertEquals(FeedConnectionStatus.CONNECTED, state.chartConnectionStatus)
    }

    @Test
    fun thrownCandleProviderErrorBecomesVisibleChartStatus() = runBlocking {
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
                throw IllegalStateException("Candle endpoint timed out")
            }
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> =
                throw AssertionError("Analysis must not run without candles")
        }

        val state = MarketWorkspaceLoader(repository, engine).refresh("XAUUSD", "15m")

        assertEquals(emptyList<Candle>(), state.candles)
        assertNull(state.analysis)
        assertTrue(state.chartStatus.contains("Candle endpoint timed out"))
        assertEquals(FeedConnectionStatus.ERROR, state.chartConnectionStatus)
    }

    @Test
    fun rejectsAnalysisSnapshotsForDifferentSymbolOrTimeframe() = runBlocking {
        val candles = validCandles()
        val mismatchedSnapshots = listOf(
            IctAnalysisSnapshot(
                symbol = "EURUSD",
                timeframe = "15m",
                availability = AnalysisAvailability.READY,
                structureEvents = emptyList(),
                liquidityReferences = emptyList(),
                evaluatedAtEpochMillis = candles.last().timestampMillis
            ),
            IctAnalysisSnapshot(
                symbol = "XAUUSD",
                timeframe = "1h",
                availability = AnalysisAvailability.READY,
                structureEvents = emptyList(),
                liquidityReferences = emptyList(),
                evaluatedAtEpochMillis = candles.last().timestampMillis
            )
        )
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }

        mismatchedSnapshots.forEach { mismatchedSnapshot ->
            val engine = object : IctAnalysisEngine {
                override suspend fun analyse(
                    symbol: String,
                    timeframe: String,
                    candles: List<Candle>
                ): MarketDataResult<IctAnalysisSnapshot> =
                    MarketDataResult.Success(mismatchedSnapshot)
            }

            val state = MarketWorkspaceLoader(repository, engine).refresh("XAUUSD", "15m")

            assertEquals(candles, state.candles)
            assertNull(state.analysis)
            assertTrue(state.analysisStatus.contains("mismatch"))
            assertEquals(FeedConnectionStatus.CONNECTED, state.chartConnectionStatus)
        }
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


    @Test
    fun rejectsSnapshotWithFutureEvaluationTimestamp() = runBlocking {
        val candles = validCandles()
        val snapshot = IctAnalysisSnapshot(
            symbol = "XAUUSD",
            timeframe = "15m",
            availability = AnalysisAvailability.READY,
            structureEvents = emptyList(),
            liquidityReferences = emptyList(),
            evaluatedAtEpochMillis = 1_700_000_010_000L
        )
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")
            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> = MarketDataResult.Success(snapshot)
        }

        val state = MarketWorkspaceLoader(repository, engine, nowMillis = { 1_700_000_000_000L })
            .refresh("XAUUSD", "15m")

        assertNull(state.analysis)
        assertTrue(state.analysisStatus.contains("future"))
        assertEquals(candles, state.candles)
    }

    @Test
    fun rejectsSnapshotWithStructureEventFromAnotherTimeframe() = runBlocking {
        val candles = validCandles()
        val snapshot = IctAnalysisSnapshot(
            symbol = "XAUUSD",
            timeframe = "15m",
            availability = AnalysisAvailability.READY,
            structureEvents = listOf(
                StructureEvent(
                    type = StructureEventType.BOS,
                    direction = MarketDirection.BULLISH,
                    timeframe = "1H",
                    referencePrice = 2_000.0,
                    candleCloseTimeEpochMillis = candles.last().timestampMillis,
                    closeConfirmed = true,
                    displacementConfirmed = true,
                    explanation = "Test event"
                )
            ),
            liquidityReferences = emptyList(),
            evaluatedAtEpochMillis = 1_700_030_000_000L
        )
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")
            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> = MarketDataResult.Success(snapshot)
        }

        val state = MarketWorkspaceLoader(repository, engine, nowMillis = { 1_700_030_000_000L })
            .refresh("XAUUSD", "15m")

        assertNull(state.analysis)
        assertTrue(state.analysisStatus.contains("structure evidence"))
    }


    @Test
    fun rejectsStructureEventNotAttachedToLatestVerifiedCandle() = runBlocking {
        val candles = validCandles()
        val snapshot = IctAnalysisSnapshot(
            symbol = "XAUUSD",
            timeframe = "15m",
            availability = AnalysisAvailability.READY,
            structureEvents = listOf(
                StructureEvent(
                    type = StructureEventType.BOS,
                    direction = MarketDirection.BULLISH,
                    timeframe = "15m",
                    referencePrice = 2_000.0,
                    candleCloseTimeEpochMillis = candles[candles.lastIndex - 1].timestampMillis,
                    closeConfirmed = true,
                    displacementConfirmed = true,
                    explanation = "Test event"
                )
            ),
            liquidityReferences = emptyList(),
            evaluatedAtEpochMillis = 1_700_030_000_000L
        )
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")
            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> = MarketDataResult.Success(snapshot)
        }

        val state = MarketWorkspaceLoader(repository, engine, nowMillis = { 1_700_030_000_000L })
            .refresh("XAUUSD", "15m")

        assertNull(state.analysis)
        assertTrue(state.analysisStatus.contains("structure evidence"))
    }

    @Test
    fun rejectsChochSnapshotThatClaimsDisplacement() = runBlocking {
        val candles = validCandles()
        val snapshot = IctAnalysisSnapshot(
            symbol = "XAUUSD",
            timeframe = "15m",
            availability = AnalysisAvailability.READY,
            structureEvents = listOf(
                StructureEvent(
                    type = StructureEventType.CHOCH,
                    direction = MarketDirection.BEARISH,
                    timeframe = "15m",
                    referencePrice = 2_000.0,
                    candleCloseTimeEpochMillis = candles.last().timestampMillis,
                    closeConfirmed = true,
                    displacementConfirmed = true,
                    explanation = "Test event"
                )
            ),
            liquidityReferences = emptyList(),
            evaluatedAtEpochMillis = 1_700_030_000_000L
        )
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")
            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(candles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> = MarketDataResult.Success(snapshot)
        }

        val state = MarketWorkspaceLoader(repository, engine, nowMillis = { 1_700_030_000_000L })
            .refresh("XAUUSD", "15m")

        assertNull(state.analysis)
        assertTrue(state.analysisStatus.contains("structure evidence"))
    }

    @Test
    fun formingCandlesAreDisplayedAsUnverifiedPreviewButNeverAnalysed() = runBlocking {
        val formingCandles = validCandles().toMutableList().also { candles ->
            candles[candles.lastIndex] = candles.last().copy(isClosed = false)
        }
        var analysisCalls = 0
        val repository = object : MarketDataRepository {
            override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> =
                MarketDataResult.Unavailable("No quote")

            override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
                MarketDataResult.Success(formingCandles)
        }
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> {
                analysisCalls++
                return MarketDataResult.Unavailable("Must not analyse forming candles")
            }
        }

        val state = MarketWorkspaceLoader(repository, engine).refresh("XAUUSD", "15m")

        assertEquals(formingCandles, state.candles)
        assertNull(state.analysis)
        assertEquals(0, analysisCalls)
        assertTrue(state.chartStatus.contains("Unconfirmed OHLC preview"))
        assertTrue(state.analysisStatus.contains("only provider-confirmed closed candles"))
        assertEquals(FeedConnectionStatus.UNVERIFIED, state.chartConnectionStatus)
    }

    private fun validCandles(): List<Candle> = (0 until 30).map { index ->
        val open = 2000.0 + index * 0.1
        Candle(
            timestampMillis = 1_700_000_000_000L + index * 900_000L,
            open = open,
            high = open + 0.4,
            low = open - 0.2,
            close = open + 0.2,
            isClosed = true
        )
    }
}

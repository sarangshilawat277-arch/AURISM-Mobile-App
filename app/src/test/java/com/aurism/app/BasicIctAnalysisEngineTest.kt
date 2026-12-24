package com.aurism.app

import com.aurism.app.data.Candle
import com.aurism.app.data.MarketDataResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BasicIctAnalysisEngineTest {

    private fun series(breakout: Boolean, displacement: Boolean): List<Candle> {
        val candles = (0 until 30).map { index ->
            Candle(
                timestampMillis = 1_000_000L + index * 60_000L,
                open = 2_000.0,
                high = 2_009.0,
                low = 1_999.0,
                close = 2_008.0,
                isClosed = true
            )
        }.toMutableList()

        // A confirmed swing high: two candles on either side have lower highs.
        candles[25] = candles[25].copy(high = 2_010.0)
        val finalOpen = 2_008.0
        val finalClose = when {
            !breakout -> 2_005.0
            displacement -> 2_020.0
            else -> 2_011.0
        }
        candles[29] = Candle(
            timestampMillis = 1_000_000L + 29 * 60_000L,
            open = finalOpen,
            high = maxOf(finalOpen, finalClose) + 1.0,
            low = minOf(finalOpen, finalClose) - 1.0,
            close = finalClose,
            isClosed = true
        )
        return candles
    }


    private fun bullishStructureSeries(finalClose: Double): List<Candle> {
        val data = (0 until 30).map { index ->
            Candle(
                timestampMillis = 1_000_000L + index * 60_000L,
                open = 2_000.0,
                high = 2_008.0,
                low = 1_998.0,
                close = 2_005.0,
                isClosed = true
            )
        }.toMutableList()
        data[8] = data[8].copy(high = 2_010.0)
        data[18] = data[18].copy(high = 2_020.0)
        data[12] = data[12].copy(low = 1_990.0)
        data[22] = data[22].copy(low = 1_995.0)
        data[29] = Candle(
            timestampMillis = 1_000_000L + 29 * 60_000L,
            open = 2_000.0,
            high = 2_001.0,
            low = minOf(1_993.0, finalClose),
            close = finalClose,
            isClosed = true
        )
        return data
    }


    private fun bearishStructureSeries(finalClose: Double): List<Candle> {
        val data = (0 until 30).map { index ->
            Candle(
                timestampMillis = 1_000_000L + index * 60_000L,
                open = 2_000.0,
                high = 2_002.0,
                low = 1_993.0,
                close = 1_995.0,
                isClosed = true
            )
        }.toMutableList()
        data[8] = data[8].copy(high = 2_010.0)
        data[18] = data[18].copy(high = 2_008.0)
        data[12] = data[12].copy(low = 1_990.0)
        data[22] = data[22].copy(low = 1_988.0)
        data[29] = Candle(
            timestampMillis = 1_000_000L + 29 * 60_000L,
            open = 2_003.0,
            high = maxOf(2_010.0, finalClose + 1.0),
            low = 2_002.0,
            close = finalClose,
            isClosed = true
        )
        return data
    }

    @Test
    fun reportsBullishBosOnlyWhenCloseAndDisplacementArePresent() = runBlocking {
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )
        val result = engine.analyse("XAUUSD", "1m", series(true, true))

        assertTrue(result is MarketDataResult.Success)
        val snapshot = (result as MarketDataResult.Success).value
        assertEquals(AnalysisAvailability.READY, snapshot.availability)
        assertEquals(StructureEventType.BOS, snapshot.structureEvents.single().type)
        assertEquals(MarketDirection.BULLISH, snapshot.structureEvents.single().direction)
        assertTrue(snapshot.structureEvents.single().meetsBosEvidenceRule)
    }

    @Test
    fun reportsBearishBosOnlyWhenCloseAndDisplacementArePresent() = runBlocking {
        val data = (0 until 30).map { index ->
            Candle(
                timestampMillis = 1_000_000L + index * 60_000L,
                open = 2_000.0,
                high = 2_009.0,
                low = 1_999.0,
                close = 2_008.0,
                isClosed = true
            )
        }.toMutableList()
        // Confirmed swing low with two higher lows on each side.
        data[25] = data[25].copy(low = 1_990.0)
        data[29] = Candle(
            timestampMillis = 1_000_000L + 29 * 60_000L,
            open = 2_000.0,
            high = 2_001.0,
            low = 1_979.0,
            close = 1_980.0,
            isClosed = true
        )
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )

        val result = engine.analyse("XAUUSD", "1m", data)

        assertTrue(result is MarketDataResult.Success)
        val event = (result as MarketDataResult.Success).value.structureEvents.single()
        assertEquals(StructureEventType.BOS, event.type)
        assertEquals(MarketDirection.BEARISH, event.direction)
        assertTrue(event.meetsBosEvidenceRule)
    }

    @Test
    fun closeWithoutDisplacementDoesNotCreateBos() = runBlocking {
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )
        val result = engine.analyse("XAUUSD", "1m", series(true, false))

        assertTrue(result is MarketDataResult.Success)
        val snapshot = (result as MarketDataResult.Success).value
        assertTrue(snapshot.structureEvents.isEmpty())
    }

    @Test
    fun wickOnlySweepAboveSwingHighDoesNotCreateBos() = runBlocking {
        val data = series(false, false).toMutableList()
        data[29] = data[29].copy(high = 2_025.0)
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )

        val result = engine.analyse("XAUUSD", "1m", data)

        assertTrue(result is MarketDataResult.Success)
        val snapshot = (result as MarketDataResult.Success).value
        assertTrue(snapshot.structureEvents.isEmpty())
    }

    @Test
    fun unavailableFreshnessReturnsNoStructureEvents() = runBlocking {
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 9_000_000L },
            maximumDataAgeMillis = 30_000L
        )
        val result = engine.analyse("XAUUSD", "1m", series(true, true))

        assertTrue(result is MarketDataResult.Success)
        val snapshot = (result as MarketDataResult.Success).value
        assertEquals(AnalysisAvailability.STALE_DATA, snapshot.availability)
        assertTrue(snapshot.structureEvents.isEmpty())
    }


    @Test
    fun classifiesOpposingCloseWithoutDisplacementAsChoch() = runBlocking {
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            displacementMultiple = 1.5
        )
        val result = engine.analyse("XAUUSD", "1m", bullishStructureSeries(1_994.0))
        assertTrue(result is MarketDataResult.Success)
        val event = (result as MarketDataResult.Success).value.structureEvents.single()
        assertEquals(StructureEventType.CHOCH, event.type)
        assertEquals(MarketDirection.BEARISH, event.direction)
        assertTrue(event.closeConfirmed)
        assertTrue(!event.displacementConfirmed)
    }

    @Test
    fun classifiesOpposingCloseWithDisplacementAsMss() = runBlocking {
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            displacementMultiple = 1.5
        )
        val result = engine.analyse("XAUUSD", "1m", bullishStructureSeries(1_980.0))
        assertTrue(result is MarketDataResult.Success)
        val event = (result as MarketDataResult.Success).value.structureEvents.single()
        assertEquals(StructureEventType.MSS, event.type)
        assertEquals(MarketDirection.BEARISH, event.direction)
        assertTrue(event.closeConfirmed)
        assertTrue(event.displacementConfirmed)
    }


    @Test
    fun classifiesBullishOpposingCloseWithoutDisplacementAsChoch() = runBlocking {
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )
        val result = engine.analyse("XAUUSD", "1m", bearishStructureSeries(2_009.0))
        assertTrue(result is MarketDataResult.Success)
        val event = (result as MarketDataResult.Success).value.structureEvents.single()
        assertEquals(StructureEventType.CHOCH, event.type)
        assertEquals(MarketDirection.BULLISH, event.direction)
        assertTrue(event.closeConfirmed)
        assertTrue(!event.displacementConfirmed)
    }

    @Test
    fun classifiesBullishOpposingCloseWithDisplacementAsMss() = runBlocking {
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )
        val result = engine.analyse("XAUUSD", "1m", bearishStructureSeries(2_020.0))
        assertTrue(result is MarketDataResult.Success)
        val event = (result as MarketDataResult.Success).value.structureEvents.single()
        assertEquals(StructureEventType.MSS, event.type)
        assertEquals(MarketDirection.BULLISH, event.direction)
        assertTrue(event.closeConfirmed)
        assertTrue(event.displacementConfirmed)
    }

    @Test
    fun detectsEqualHighsWithinConfiguredTolerance() = runBlocking {
        val data = series(false, false).toMutableList()
        listOf(8, 20).forEach { index -> data[index] = data[index].copy(high = 2_015.0) }
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            equalLevelTolerancePrice = 0.5
        )
        val result = engine.analyse("XAUUSD", "15m", data)
        assertTrue(result is MarketDataResult.Success)
        val snapshot = (result as MarketDataResult.Success).value
        assertTrue(snapshot.liquidityReferences.any {
            it.type == LiquidityType.EQUAL_HIGHS && it.zone.lowerPrice == 2_015.0
        })
    }

    @Test
    fun doesNotGroupHighsOutsideConfiguredTolerance() = runBlocking {
        val data = series(false, false).toMutableList()
        data[8] = data[8].copy(high = 2_015.0)
        data[20] = data[20].copy(high = 2_015.6)
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            equalLevelTolerancePrice = 0.5
        )

        val result = engine.analyse("XAUUSD", "15m", data)

        assertTrue(result is MarketDataResult.Success)
        val snapshot = (result as MarketDataResult.Success).value
        assertTrue(snapshot.liquidityReferences.none {
            it.type == LiquidityType.EQUAL_HIGHS
        })
    }

    @Test
    fun groupsThreeNearbyEqualHighsIntoOneLiquidityZone() = runBlocking {
        val data = series(false, false).toMutableList()
        data[8] = data[8].copy(high = 2_015.0)
        data[20] = data[20].copy(high = 2_015.2)
        data[26] = data[26].copy(high = 2_015.4)
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            equalLevelTolerancePrice = 0.5
        )

        val result = engine.analyse("XAUUSD", "15m", data)

        assertTrue(result is MarketDataResult.Success)
        val equalHighs = (result as MarketDataResult.Success).value.liquidityReferences
            .filter { it.type == LiquidityType.EQUAL_HIGHS }
        assertEquals(1, equalHighs.size)
        assertEquals(2_015.0, equalHighs.single().zone.lowerPrice, 0.0001)
        assertEquals(2_015.4, equalHighs.single().zone.upperPrice, 0.0001)
    }

    @Test
    fun groupsThreeNearbyEqualLowsIntoOneLiquidityZone() = runBlocking {
        val data = series(false, false).toMutableList()
        data[8] = data[8].copy(low = 1_985.0)
        data[20] = data[20].copy(low = 1_985.2)
        data[26] = data[26].copy(low = 1_985.4)
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            equalLevelTolerancePrice = 0.5
        )

        val result = engine.analyse("XAUUSD", "15m", data)

        assertTrue(result is MarketDataResult.Success)
        val equalLows = (result as MarketDataResult.Success).value.liquidityReferences
            .filter { it.type == LiquidityType.EQUAL_LOWS }
        assertEquals(1, equalLows.size)
        assertEquals(1_985.0, equalLows.single().zone.lowerPrice, 0.0001)
        assertEquals(1_985.4, equalLows.single().zone.upperPrice, 0.0001)
    }

    @Test
    fun detectsEqualLowsWithinConfiguredTolerance() = runBlocking {
        val data = series(false, false).toMutableList()
        listOf(8, 20).forEach { index -> data[index] = data[index].copy(low = 1_990.0) }
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )
        val result = engine.analyse("XAUUSD", "15m", data)
        assertTrue(result is MarketDataResult.Success)
        val snapshot = (result as MarketDataResult.Success).value
        assertTrue(snapshot.liquidityReferences.any {
            it.type == LiquidityType.EQUAL_LOWS && it.zone.lowerPrice == 1_990.0
        })
    }


    @Test
    fun reportsMostRecentConfirmedPreviousHighAndLow() = runBlocking {
        val data = series(false, false).toMutableList()
        data[20] = data[20].copy(low = 1_988.0)
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )
        val result = engine.analyse("XAUUSD", "1H", data)
        assertTrue(result is MarketDataResult.Success)
        val references = (result as MarketDataResult.Success).value.liquidityReferences
        assertTrue(references.any {
            it.type == LiquidityType.PREVIOUS_HIGH && it.zone.lowerPrice == 2_010.0
        })
        assertTrue(references.any {
            it.type == LiquidityType.PREVIOUS_LOW && it.zone.lowerPrice == 1_988.0
        })
    }


    @Test
    fun wickOnlySweepBelowSwingLowDoesNotCreateBos() = runBlocking {
        val data = (0 until 30).map { index ->
            Candle(
                timestampMillis = 1_000_000L + index * 60_000L,
                open = 2_000.0,
                high = 2_009.0,
                low = 1_999.0,
                close = 2_008.0,
                isClosed = true
            )
        }.toMutableList()
        data[25] = data[25].copy(low = 1_990.0)
        data[29] = data[29].copy(low = 1_975.0, open = 2_008.0, close = 2_005.0)
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )

        val result = engine.analyse("XAUUSD", "1m", data)

        assertTrue(result is MarketDataResult.Success)
        assertTrue((result as MarketDataResult.Success).value.structureEvents.isEmpty())
    }

    @Test
    fun formingLatestCandleNeverProducesStructureEvent() = runBlocking {
        val data = series(true, true).toMutableList()
        data[29] = data[29].copy(isClosed = false)
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )

        val result = engine.analyse("XAUUSD", "1m", data)

        assertTrue(result is MarketDataResult.Success)
        val snapshot = (result as MarketDataResult.Success).value
        assertEquals(AnalysisAvailability.SOURCE_UNAVAILABLE, snapshot.availability)
        assertTrue(snapshot.structureEvents.isEmpty())
    }

    @Test
    fun keepsTwoDistinctEqualHighClustersSeparate() = runBlocking {
        val data = series(false, false).toMutableList()
        mapOf(
            5 to 2_015.0,
            10 to 2_020.0,
            15 to 2_015.2,
            20 to 2_020.2
        ).forEach { (index, high) ->
            data[index] = data[index].copy(high = high)
        }
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            equalLevelTolerancePrice = 0.5
        )

        val result = engine.analyse("XAUUSD", "15m", data)

        assertTrue(result is MarketDataResult.Success)
        val equalHighs = (result as MarketDataResult.Success).value.liquidityReferences
            .filter { it.type == LiquidityType.EQUAL_HIGHS }
        assertEquals(2, equalHighs.size)
        assertTrue(equalHighs.any {
            it.zone.lowerPrice == 2_015.0 && it.zone.upperPrice == 2_015.2
        })
        assertTrue(equalHighs.any {
            it.zone.lowerPrice == 2_020.0 && it.zone.upperPrice == 2_020.2
        })
    }


    @Test
    fun keepsTwoDistinctEqualLowClustersSeparate() = runBlocking {
        val data = series(false, false).toMutableList()
        mapOf(
            5 to 1_985.0,
            10 to 1_990.0,
            15 to 1_985.2,
            20 to 1_990.2
        ).forEach { (index, low) ->
            data[index] = data[index].copy(low = low)
        }
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            equalLevelTolerancePrice = 0.5
        )

        val result = engine.analyse("XAUUSD", "15m", data)

        assertTrue(result is MarketDataResult.Success)
        val equalLows = (result as MarketDataResult.Success).value.liquidityReferences
            .filter { it.type == LiquidityType.EQUAL_LOWS }
        assertEquals(2, equalLows.size)
        assertTrue(equalLows.any {
            it.zone.lowerPrice == 1_985.0 && it.zone.upperPrice == 1_985.2
        })
        assertTrue(equalLows.any {
            it.zone.lowerPrice == 1_990.0 && it.zone.upperPrice == 1_990.2
        })
    }


    @Test
    fun closeExactlyAtSwingHighDoesNotCountAsStructureBreak() = runBlocking {
        val data = series(false, false).toMutableList()
        data[29] = Candle(
            timestampMillis = 1_000_000L + 29 * 60_000L,
            open = 2_008.0,
            high = 2_011.0,
            low = 2_007.0,
            close = 2_010.0,
            isClosed = true
        )
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L }
        )

        val result = engine.analyse("XAUUSD", "1m", data)

        assertTrue(result is MarketDataResult.Success)
        assertTrue((result as MarketDataResult.Success).value.structureEvents.isEmpty())
    }

    @Test
    fun displacementJustBelowConfiguredMultipleDoesNotQualify() = runBlocking {
        val data = series(true, true).toMutableList()
        data[29] = data[29].copy(close = 2_019.99, high = 2_020.99)
        val engine = BasicIctAnalysisEngine(
            nowMillis = { 1_000_000L + 29 * 60_000L + 1_000L },
            displacementMultiple = 1.5
        )

        val result = engine.analyse("XAUUSD", "1m", data)

        assertTrue(result is MarketDataResult.Success)
        assertTrue((result as MarketDataResult.Success).value.structureEvents.isEmpty())
    }

}

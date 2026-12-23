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
                close = 2_008.0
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
            close = finalClose
        )
        return candles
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
}

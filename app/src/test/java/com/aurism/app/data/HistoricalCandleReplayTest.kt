package com.aurism.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import com.aurism.app.IctAnalysisEngine
import com.aurism.app.IctAnalysisSnapshot
import com.aurism.app.AnalysisAvailability
import kotlinx.coroutines.runBlocking
import org.junit.Test

class HistoricalCandleReplayTest {
    private fun history(count: Int = 4) = (0 until count).map { index ->
        Candle(
            timestampMillis = (index + 1L) * 60_000L,
            open = 2_000.0 + index,
            high = 2_005.0 + index,
            low = 1_995.0 + index,
            close = 2_002.0 + index,
            isClosed = true
        )
    }

    @Test
    fun replayStartsAtFirstClosedCandleWithoutFutureBars() {
        val replay = HistoricalCandleReplay.from(history())
        assertEquals(0, replay.currentIndex)
        assertEquals(listOf(history().first()), replay.visibleCandles)
        assertEquals(history().first(), replay.currentCandle)
        assertFalse(replay.isAtEnd)
    }

    @Test
    fun steppingForwardRevealsExactlyOneAdditionalCandle() {
        val candles = history()
        val replay = HistoricalCandleReplay.from(candles).stepForward()
        assertEquals(1, replay.currentIndex)
        assertEquals(candles.take(2), replay.visibleCandles)
        assertEquals(candles[1], replay.currentCandle)
    }

    @Test
    fun steppingBackNeverMovesBeforeFirstCandle() {
        val replay = HistoricalCandleReplay.from(history())
        assertSame(replay, replay.stepBack())
        assertTrue(replay.stepForward().stepBack().isAtStart)
    }

    @Test
    fun steppingForwardNeverMovesBeyondLastCandle() {
        val replay = HistoricalCandleReplay.from(history())
        val end = repeat(10) { /* intentionally exercise bounded stepping below */ }
            .let { (0 until 10).fold(replay) { state, _ -> state.stepForward() } }
        assertTrue(end.isAtEnd)
        assertEquals(4, end.visibleCandles.size)
        assertSame(end, end.stepForward())
    }

    @Test
    fun seekUsesLatestCandleAtOrBeforeRequestedCloseTime() {
        val replay = HistoricalCandleReplay.from(history()).seekTo(150_000L)
        assertEquals(1, replay?.currentIndex)
        assertEquals(120_000L, replay?.currentCandle?.timestampMillis)
    }

    @Test
    fun seekToIndexMovesDirectlyAndRejectsOutOfRangeIndexes() {
        val start = HistoricalCandleReplay.from(history())
        val middle = start.seekToIndex(2)
        assertEquals(2, middle.currentIndex)
        assertEquals(history().take(3), middle.visibleCandles)
        assertSame(middle, middle.seekToIndex(2))
        assertEquals(3, middle.seekToIndex(3).currentIndex)
        try {
            middle.seekToIndex(4)
            throw AssertionError("Expected out-of-range index to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("outside"))
        }
    }

    @Test
    fun seekBeforeHistoryReturnsNullAndAfterHistoryStopsAtEnd() {
        val start = HistoricalCandleReplay.from(history())
        assertNull(start.seekTo(59_999L))
        assertTrue(start.seekTo(999_999L)!!.isAtEnd)
    }

    @Test
    fun formingCandlesAreRejectedRatherThanIncludedInReplay() {
        val candles = history().toMutableList()
        candles[candles.lastIndex] = candles.last().copy(isClosed = false)
        try {
            HistoricalCandleReplay.from(candles)
            throw AssertionError("Expected forming candle input to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("closed candles only"))
        }
    }

    @Test
    fun analysisReceivesOnlyCandlesVisibleAtReplayCursor() = runBlocking {
        val replay = HistoricalCandleReplay.from(history()).stepForward()
        var received: List<Candle>? = null
        val engine = object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> {
                received = candles
                return MarketDataResult.Success(
                    IctAnalysisSnapshot(
                        symbol = symbol,
                        timeframe = timeframe,
                        availability = AnalysisAvailability.INSUFFICIENT_DATA,
                        structureEvents = emptyList(),
                        liquidityReferences = emptyList(),
                        evaluatedAtEpochMillis = candles.last().timestampMillis
                    )
                )
            }
        }

        replay.analyseCurrent("XAUUSD", "1m", engine)

        assertEquals(history().take(2), received)
        assertEquals(2, received!!.size)
        assertTrue(received!!.all { it.isClosed })
    }

    @Test(expected = IllegalArgumentException::class)
    fun analysisRejectsBlankSymbol(): Unit = runBlocking {
        HistoricalCandleReplay.from(history()).analyseCurrent(" ", "1m", object : IctAnalysisEngine {
            override suspend fun analyse(
                symbol: String,
                timeframe: String,
                candles: List<Candle>
            ): MarketDataResult<IctAnalysisSnapshot> = error("Engine must not be called")
        })
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidOhlcValuesAreRejected() {
        val candles = history().toMutableList()
        candles[1] = candles[1].copy(high = candles[1].close - 1.0)
        HistoricalCandleReplay.from(candles)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonFinitePricesAreRejected() {
        val candles = history().toMutableList()
        candles[1] = candles[1].copy(close = Double.NaN)
        HistoricalCandleReplay.from(candles)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeVolumeIsRejected() {
        val candles = history().toMutableList()
        candles[1] = candles[1].copy(volume = -1.0)
        HistoricalCandleReplay.from(candles)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeTimestampIsRejected() {
        val candles = history().toMutableList()
        candles[1] = candles[1].copy(timestampMillis = -1L)
        HistoricalCandleReplay.from(candles)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyHistoryIsRejected() {
        HistoricalCandleReplay.from(emptyList())
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateTimestampsAreRejected() {
        val candles = history().toMutableList()
        candles[2] = candles[2].copy(timestampMillis = candles[1].timestampMillis)
        HistoricalCandleReplay.from(candles)
    }

    @Test(expected = IllegalArgumentException::class)
    fun outOfOrderTimestampsAreRejected() {
        val candles = history().toMutableList()
        candles[2] = candles[2].copy(timestampMillis = 30_000L)
        HistoricalCandleReplay.from(candles)
    }
}

package com.aurism.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Test

class StreamingCandleHistoryTest {
    @Test
    fun accumulatesCompletedCandlesAndKeepsLatestFormingCandle() {
        val history = StreamingCandleHistory(maxCandles = 3)
        val first = history.accept(state(completed = emptyList(), forming = candle(0, false)))
        assertEquals(1, first.chartCandles.size)
        assertFalse(first.chartCandles.single().isClosed)

        val second = history.accept(state(completed = listOf(candle(0, true)), forming = candle(60_000, false)))
        assertEquals(listOf(1L, 60_001L), second.chartCandles.map { it.timestampMillis })
        assertTrue(second.closedCandles.single().isClosed)
        assertFalse(second.formingCandle!!.isClosed)
    }

    @Test
    fun boundsHistoryWithoutDroppingCurrentCandle() {
        val history = StreamingCandleHistory(maxCandles = 2)
        history.accept(state(listOf(candle(0, true)), candle(60_000, false)))
        val result = history.accept(state(listOf(candle(60_000, true)), candle(120_000, false)))
        assertEquals(listOf(1L, 60_001L, 120_001L), result.chartCandles.map { it.timestampMillis })

        val trimmed = history.accept(state(listOf(candle(120_000, true)), candle(180_000, false)))
        assertEquals(listOf(60_001L, 120_001L, 180_001L), trimmed.chartCandles.map { it.timestampMillis })
    }

    @Test
    fun observeAccumulatesPipelineEventsIntoChartSnapshots() = runBlocking {
        val history = StreamingCandleHistory()
        val events = listOf(
            state(emptyList(), candle(0, false)),
            state(listOf(candle(0, true)), candle(60_000, false)),
            StreamingCandlePipelineState(
                MarketQuoteStreamStatus.UNAVAILABLE,
                message = "stream ended"
            )
        )

        val snapshots = history.observe(events.asFlow()).toList()

        assertEquals(listOf(1, 2, 2), snapshots.map { it.chartCandles.size })
        assertEquals(listOf(1L, 60_001L), snapshots.last().chartCandles.map { it.timestampMillis })
        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, snapshots.last().status)
    }

    @Test
    fun disconnectRetainsLastVerifiedCandlesAndFormingCandle() {
        val history = StreamingCandleHistory()
        history.accept(state(listOf(candle(0, true)), candle(60_000, false)))
        val disconnected = history.accept(
            StreamingCandlePipelineState(MarketQuoteStreamStatus.UNAVAILABLE, message = "stream ended")
        )
        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, disconnected.status)
        assertEquals(2, disconnected.chartCandles.size)
        assertEquals("stream ended", disconnected.message)
    }

    @Test
    fun reconnectingInsideSameBucketPreservesPreDisconnectCandleRange() {
        val history = StreamingCandleHistory()
        history.accept(
            state(emptyList(), candle(60_000, false).copy(open = 2000.0, high = 2004.0, low = 1998.0, close = 2001.0))
        )

        val resumed = history.accept(
            state(emptyList(), candle(60_000, false).copy(open = 2002.0, high = 2003.0, low = 2000.0, close = 2002.5))
        )

        val forming = requireNotNull(resumed.formingCandle)
        assertEquals(2000.0, forming.open, 0.0)
        assertEquals(2004.0, forming.high, 0.0)
        assertEquals(1998.0, forming.low, 0.0)
        assertEquals(2002.5, forming.close, 0.0)
    }

    @Test
    fun reconnectDoesNotDoubleCountAmbiguousProviderVolume() {
        val history = StreamingCandleHistory()
        history.accept(
            state(
                emptyList(),
                candle(60_000, false).copy(volume = 12.0)
            )
        )

        val resumed = history.accept(
            state(
                emptyList(),
                candle(60_000, false).copy(volume = 5.0)
            )
        )

        assertEquals(null, resumed.formingCandle?.volume)
    }

    @Test
    fun rejectsFormingCandleThatDuplicatesLatestClosedCandle() {
        val history = StreamingCandleHistory()
        history.accept(state(listOf(candle(0, true)), forming = null))

        val invalid = history.accept(state(emptyList(), forming = candle(0, false)))

        assertEquals(MarketQuoteStreamStatus.INVALID, invalid.status)
        assertEquals(listOf(1L), invalid.chartCandles.map { it.timestampMillis })
        assertTrue(invalid.formingCandle == null)
    }

    @Test
    fun rejectsInvalidOhlcAndNonFiniteVolumeWithoutChangingHistory() {
        val history = StreamingCandleHistory()
        history.accept(state(listOf(candle(0, true)), candle(60_000, false)))
        val invalidOhlc = candle(120_000, true).copy(high = 1999.0)
        val invalid = history.accept(state(listOf(invalidOhlc), candle(180_000, false)))
        assertEquals(MarketQuoteStreamStatus.INVALID, invalid.status)
        assertEquals(listOf(1L, 60_001L), invalid.chartCandles.map { it.timestampMillis })

        val invalidLow = candle(120_000, true).copy(low = 2000.25)
        val invalidLowResult = history.accept(state(listOf(invalidLow), candle(180_000, false)))
        assertEquals(MarketQuoteStreamStatus.INVALID, invalidLowResult.status)
        assertEquals(listOf(1L, 60_001L), invalidLowResult.chartCandles.map { it.timestampMillis })

        val invalidVolume = candle(120_000, true).copy(volume = Double.NaN)
        val invalidVolumeResult = history.accept(state(listOf(invalidVolume), candle(180_000, false)))
        assertEquals(MarketQuoteStreamStatus.INVALID, invalidVolumeResult.status)
        assertEquals(listOf(1L, 60_001L), invalidVolumeResult.chartCandles.map { it.timestampMillis })
    }

    @Test
    fun rejectsInconsistentCandleStateWithoutChangingHistory() {
        val history = StreamingCandleHistory()
        history.accept(state(listOf(candle(0, true)), candle(60_000, false)))
        val invalid = history.accept(state(listOf(candle(120_000, false)), candle(180_000, false)))
        assertEquals(MarketQuoteStreamStatus.INVALID, invalid.status)
        assertEquals(listOf(1L, 60_001L), invalid.chartCandles.map { it.timestampMillis })
    }

    @Test
    fun rejectsZeroEpochTimestampToMatchMarketDataValidation() {
        val history = StreamingCandleHistory()
        history.accept(state(emptyList(), candle(60_000, false)))
        val zeroTimestamp = Candle(0L, 2000.0, 2001.0, 1999.0, 2000.5, isClosed = true)

        val invalid = history.accept(state(listOf(zeroTimestamp), candle(120_000, false)))

        assertEquals(MarketQuoteStreamStatus.INVALID, invalid.status)
        assertEquals(listOf(60_001L), invalid.chartCandles.map { it.timestampMillis })
    }

    private fun state(completed: List<Candle>, forming: Candle?) =
        StreamingCandlePipelineState(MarketQuoteStreamStatus.CONNECTED, completed, forming, "test")

    private fun candle(timestamp: Long, closed: Boolean) =
        Candle(timestamp + 1L, 2000.0, 2001.0, 1999.0, 2000.5, isClosed = closed)

    @Test
    fun chartWorkspaceSeparatesFormingDisplayFromClosedAnalysisCandles() = runBlocking {
        val workspace = StreamingChartWorkspace()
        val events = listOf(
            state(emptyList(), candle(0, false)),
            state(listOf(candle(0, true)), candle(60_000, false)),
            state(listOf(candle(60_000, true)), candle(120_000, false))
        )

        val snapshots = workspace.observe(events.asFlow()).toList()
        val latest = snapshots.last()

        assertEquals(listOf(1L, 60_001L, 120_001L), latest.chartCandles.map { it.timestampMillis })
        assertEquals(listOf(1L, 60_001L), latest.analysisCandles.map { it.timestampMillis })
        assertTrue(latest.analysisCandles.all { it.isClosed })
        assertFalse(latest.formingCandle!!.isClosed)
        assertEquals(120_001L, latest.formingCandle!!.timestampMillis)
    }

    @Test
    fun chartWorkspaceKeepsVerifiedHistoryWhenStreamDisconnects() = runBlocking {
        val workspace = StreamingChartWorkspace()
        val events = listOf(
            state(listOf(candle(0, true)), candle(60_000, false)),
            StreamingCandlePipelineState(MarketQuoteStreamStatus.UNAVAILABLE, message = "offline")
        )

        val latest = workspace.observe(events.asFlow()).toList().last()

        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, latest.status)
        assertEquals(listOf(1L, 60_001L), latest.chartCandles.map { it.timestampMillis })
        assertEquals(listOf(1L), latest.analysisCandles.map { it.timestampMillis })
        assertEquals("offline", latest.message)
    }
}

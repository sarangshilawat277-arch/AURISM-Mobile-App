package com.aurism.app

import com.aurism.app.data.Candle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IctAnalysisPreconditionsTest {

    private fun candles(
        count: Int = 30,
        startMillis: Long = 1_000_000L,
        stepMillis: Long = 60_000L
    ) = (0 until count).map { index ->
        Candle(
            timestampMillis = startMillis + index * stepMillis,
            open = 2_000.0,
            high = 2_005.0,
            low = 1_995.0,
            close = 2_002.0,
            volume = 10.0,
            isClosed = true
        )
    }

    @Test
    fun validFreshSeriesIsReadyButNotAnAnalysisSignal() {
        val result = IctAnalysisPreconditions.evaluate(
            symbol = "XAUUSD",
            timeframe = "15m",
            candles = candles(),
            nowEpochMillis = 3_000_000L,
            maximumDataAgeMillis = 300_000L
        )

        assertEquals(AnalysisAvailability.READY, result.availability)
        assertTrue(result.canAnalyse)
        assertTrue(result.notes.single().contains("no ICT event"))
    }

    @Test
    fun tooFewCandlesAreInsufficient() {
        val result = IctAnalysisPreconditions.evaluate(
            "XAUUSD", "15m", candles(count = 10), 3_000_000L, 300_000L
        )

        assertEquals(AnalysisAvailability.INSUFFICIENT_DATA, result.availability)
        assertFalse(result.canAnalyse)
    }

    @Test
    fun staleCandlesAreNotReady() {
        val result = IctAnalysisPreconditions.evaluate(
            "XAUUSD", "15m", candles(), 10_000_000L, 300_000L
        )

        assertEquals(AnalysisAvailability.STALE_DATA, result.availability)
        assertFalse(result.canAnalyse)
    }

    @Test
    fun candleAgeExactlyAtFreshnessLimitIsAccepted() {
        val latestTimestamp = candles().last().timestampMillis
        val result = IctAnalysisPreconditions.evaluate(
            symbol = "XAUUSD",
            timeframe = "15m",
            candles = candles(),
            nowEpochMillis = latestTimestamp + 300_000L,
            maximumDataAgeMillis = 300_000L
        )

        assertEquals(AnalysisAvailability.READY, result.availability)
        assertTrue(result.canAnalyse)
    }

    @Test
    fun candleAgeOneMillisecondBeyondFreshnessLimitIsStale() {
        val latestTimestamp = candles().last().timestampMillis
        val result = IctAnalysisPreconditions.evaluate(
            symbol = "XAUUSD",
            timeframe = "15m",
            candles = candles(),
            nowEpochMillis = latestTimestamp + 300_001L,
            maximumDataAgeMillis = 300_000L
        )

        assertEquals(AnalysisAvailability.STALE_DATA, result.availability)
        assertFalse(result.canAnalyse)
    }

    @Test
    fun malformedCandlesAreRejected() {
        val malformed = candles().toMutableList().also {
            it[5] = it[5].copy(high = 1_900.0)
        }
        val result = IctAnalysisPreconditions.evaluate(
            "XAUUSD", "15m", malformed, 3_000_000L, 300_000L
        )

        assertEquals(AnalysisAvailability.SOURCE_UNAVAILABLE, result.availability)
        assertFalse(result.canAnalyse)
    }

    @Test
    fun futureDatedCandlesAreRejected() {
        val result = IctAnalysisPreconditions.evaluate(
            "XAUUSD", "15m", candles(startMillis = 4_000_000L), 3_000_000L, 300_000L
        )

        assertEquals(AnalysisAvailability.SOURCE_UNAVAILABLE, result.availability)
        assertFalse(result.canAnalyse)
    }

    @Test
    fun blankSymbolIsRejected() {
        val result = IctAnalysisPreconditions.evaluate(
            " ", "15m", candles(), 3_000_000L, 300_000L
        )

        assertEquals(AnalysisAvailability.INSUFFICIENT_DATA, result.availability)
        assertFalse(result.canAnalyse)
    }

    @Test
    fun formingLatestCandleIsRejectedUntilCloseIsConfirmed() {
        val forming = candles().toMutableList().also {
            it[it.lastIndex] = it.last().copy(isClosed = false)
        }
        val result = IctAnalysisPreconditions.evaluate(
            "XAUUSD", "15m", forming, 3_000_000L, 300_000L
        )
        assertEquals(AnalysisAvailability.SOURCE_UNAVAILABLE, result.availability)
        assertFalse(result.canAnalyse)
        assertTrue(result.notes.single().contains("still forming"))
    }


    @Test
    fun formingHistoricalCandleRejectsEntireSeriesEvenWhenLatestIsClosed() {
        val series = candles().toMutableList().also {
            it[12] = it[12].copy(isClosed = false)
        }
        val result = IctAnalysisPreconditions.evaluate(
            symbol = "XAUUSD",
            timeframe = "15m",
            candles = series,
            nowEpochMillis = 3_000_000L,
            maximumDataAgeMillis = 300_000L
        )

        assertEquals(AnalysisAvailability.SOURCE_UNAVAILABLE, result.availability)
        assertFalse(result.canAnalyse)
        assertTrue(result.notes.single().contains("Candle 12 is still forming"))
    }

    @Test
    fun candleClosingExactlyAtEvaluationTimeIsAccepted() {
        val series = candles()
        val latestTimestamp = series.last().timestampMillis
        val result = IctAnalysisPreconditions.evaluate(
            symbol = "XAUUSD",
            timeframe = "15m",
            candles = series,
            nowEpochMillis = latestTimestamp,
            maximumDataAgeMillis = 300_000L
        )

        assertEquals(AnalysisAvailability.READY, result.availability)
        assertTrue(result.canAnalyse)
    }

    @Test
    fun invalidEvaluationTimestampIsRejected() {
        val result = IctAnalysisPreconditions.evaluate(
            symbol = "XAUUSD",
            timeframe = "15m",
            candles = candles(),
            nowEpochMillis = 0L,
            maximumDataAgeMillis = 300_000L
        )

        assertEquals(AnalysisAvailability.INSUFFICIENT_DATA, result.availability)
        assertFalse(result.canAnalyse)
        assertTrue(result.notes.any { it.contains("Evaluation time is invalid") })
    }

    @Test
    fun invalidFreshnessLimitIsRejected() {
        val result = IctAnalysisPreconditions.evaluate(
            symbol = "XAUUSD",
            timeframe = "15m",
            candles = candles(),
            nowEpochMillis = 3_000_000L,
            maximumDataAgeMillis = 0L
        )

        assertEquals(AnalysisAvailability.INSUFFICIENT_DATA, result.availability)
        assertFalse(result.canAnalyse)
        assertTrue(result.notes.any { it.contains("Maximum data age must be positive") })
    }

    @Test
    fun invalidMinimumCandleRequirementIsRejected() {
        val result = IctAnalysisPreconditions.evaluate(
            symbol = "XAUUSD",
            timeframe = "15m",
            candles = candles(),
            nowEpochMillis = 3_000_000L,
            maximumDataAgeMillis = 300_000L,
            minimumCandles = 0
        )

        assertEquals(AnalysisAvailability.INSUFFICIENT_DATA, result.availability)
        assertFalse(result.canAnalyse)
        assertTrue(result.notes.any { it.contains("Minimum candle count must be positive") })
    }

}

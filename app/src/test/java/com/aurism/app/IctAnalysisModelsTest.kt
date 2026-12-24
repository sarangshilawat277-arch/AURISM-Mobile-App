package com.aurism.app

import com.aurism.app.data.Candle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IctAnalysisModelsTest {

    private fun bosEvent(
        closeConfirmed: Boolean,
        displacementConfirmed: Boolean
    ) = StructureEvent(
        type = StructureEventType.BOS,
        direction = MarketDirection.BULLISH,
        timeframe = "15m",
        referencePrice = 2_050.0,
        candleCloseTimeEpochMillis = 1_700_000_000_000L,
        closeConfirmed = closeConfirmed,
        displacementConfirmed = displacementConfirmed,
        explanation = "Test evidence only"
    )

    private fun snapshot(timeframe: String, availability: AnalysisAvailability) = IctAnalysisSnapshot(
        symbol = "XAUUSD",
        timeframe = timeframe,
        availability = availability,
        structureEvents = emptyList(),
        liquidityReferences = emptyList(),
        evaluatedAtEpochMillis = 1_700_000_000_000L
    )

    @Test
    fun overlaysRequireReadySnapshotForSelectedTimeframe() {
        assertTrue(canRenderIctOverlays(snapshot("15m", AnalysisAvailability.READY), "15m"))
        assertTrue(canRenderIctOverlays(snapshot("15M", AnalysisAvailability.READY), "15m"))
        assertTrue(matchesTimeframe("1H", "1h"))
        assertTrue(matchesTimeframe(" 15M ", "15m"))
        assertFalse(matchesTimeframe("  ", "15m"))
        assertFalse(matchesTimeframe("15m", "1H"))
        assertFalse(canRenderIctOverlays(snapshot("15m", AnalysisAvailability.READY), "1H"))
        assertFalse(canRenderIctOverlays(snapshot("15m", AnalysisAvailability.STALE_DATA), "15m"))
        assertFalse(canRenderIctOverlays(snapshot("15m", AnalysisAvailability.INSUFFICIENT_DATA), "15m"))
        assertFalse(canRenderIctOverlays(snapshot("15m", AnalysisAvailability.SOURCE_UNAVAILABLE), "15m"))
        assertFalse(canRenderIctOverlays(snapshot("15m", AnalysisAvailability.READY), ""))
        assertFalse(canRenderIctOverlays(null, "15m"))
    }

    @Test
    fun nonReadySnapshotCannotCarryStructureOrLiquidityOverlays() {
        val candle = Candle(
            timestampMillis = 1_699_999_999_000L,
            open = 2_000.0,
            high = 2_010.0,
            low = 1_990.0,
            close = 2_005.0,
            isClosed = true
        )
        val staleSnapshot = snapshot("15m", AnalysisAvailability.STALE_DATA).copy(
            structureEvents = listOf(
                bosEvent(closeConfirmed = true, displacementConfirmed = true).copy(
                    candleCloseTimeEpochMillis = candle.timestampMillis
                )
            )
        )

        val error = analysisSnapshotValidationError(
            snapshot = staleSnapshot,
            requestedSymbol = "XAUUSD",
            requestedTimeframe = "15m",
            verifiedCandles = listOf(candle),
            nowEpochMillis = 1_700_000_000_000L
        )

        assertTrue(error?.contains("Non-ready snapshot") == true)
    }

    @Test
    fun rejectsBullishStructureEventWhenLatestCloseDidNotBreakReference() {
        val candle = Candle(
            timestampMillis = 1_699_999_999_000L,
            open = 2_000.0,
            high = 2_010.0,
            low = 1_990.0,
            close = 2_005.0,
            isClosed = true
        )
        val event = bosEvent(true, true).copy(
            candleCloseTimeEpochMillis = candle.timestampMillis,
            referencePrice = 2_008.0
        )
        val readySnapshot = snapshot("15m", AnalysisAvailability.READY).copy(
            structureEvents = listOf(event)
        )

        val error = analysisSnapshotValidationError(
            snapshot = readySnapshot,
            requestedSymbol = "XAUUSD",
            requestedTimeframe = "15m",
            verifiedCandles = listOf(candle),
            nowEpochMillis = 1_700_000_000_000L
        )

        assertTrue(error?.contains("invalid or mismatched structure evidence") == true)
    }

    @Test
    fun rejectsBearishStructureEventWhenLatestCandleIsNotBearish() {
        val candle = Candle(
            timestampMillis = 1_699_999_999_000L,
            open = 2_000.0,
            high = 2_010.0,
            low = 1_990.0,
            close = 2_005.0,
            isClosed = true
        )
        val event = bosEvent(true, true).copy(
            direction = MarketDirection.BEARISH,
            candleCloseTimeEpochMillis = candle.timestampMillis,
            referencePrice = 1_998.0
        )
        val readySnapshot = snapshot("15m", AnalysisAvailability.READY).copy(
            structureEvents = listOf(event)
        )

        val error = analysisSnapshotValidationError(
            snapshot = readySnapshot,
            requestedSymbol = "XAUUSD",
            requestedTimeframe = "15m",
            verifiedCandles = listOf(candle),
            nowEpochMillis = 1_700_000_000_000L
        )

        assertTrue(error?.contains("invalid or mismatched structure evidence") == true)
    }

    @Test
    fun bosRequiresBothCloseAndDisplacement() {
        assertTrue(bosEvent(true, true).meetsBosEvidenceRule)
        assertFalse(bosEvent(true, false).meetsBosEvidenceRule)
        assertFalse(bosEvent(false, true).meetsBosEvidenceRule)
        assertFalse(bosEvent(false, false).meetsBosEvidenceRule)
    }

    @Test
    fun nonBosEventsDoNotUseBosSpecificGate() {
        val event = bosEvent(true, false).copy(type = StructureEventType.CHOCH)
        assertTrue(event.meetsBosEvidenceRule)
    }

    @Test(expected = IllegalArgumentException::class)
    fun priceZoneRejectsInvertedBounds() {
        PriceZone(lowerPrice = 2_100.0, upperPrice = 2_000.0)
    }

    @Test
    fun priceZoneAcceptsOrderedBounds() {
        PriceZone(lowerPrice = 2_000.0, upperPrice = 2_100.0)
    }
    
    @Test
    fun rejectsStructureOverlayAttachedToFormingLatestCandle() {
        val candle = Candle(
            timestampMillis = 1_699_999_999_000L,
            open = 2_000.0,
            high = 2_010.0,
            low = 1_990.0,
            close = 2_005.0,
            isClosed = false
        )
        val event = bosEvent(true, true).copy(
            candleCloseTimeEpochMillis = candle.timestampMillis,
            referencePrice = 2_004.0
        )
        val readySnapshot = snapshot("15m", AnalysisAvailability.READY).copy(
            structureEvents = listOf(event)
        )

        val error = analysisSnapshotValidationError(
            snapshot = readySnapshot,
            requestedSymbol = "XAUUSD",
            requestedTimeframe = "15m",
            verifiedCandles = listOf(candle),
            nowEpochMillis = 1_700_000_000_000L
        )

        assertTrue(error?.contains("still forming") == true)
    }


    @Test
    fun snapshotValidationNormalizesTimeframeWhitespaceAndCaseAcrossEvidence() {
        val candle = Candle(
            timestampMillis = 1_699_999_999_000L,
            open = 2_000.0,
            high = 2_010.0,
            low = 1_990.0,
            close = 2_005.0,
            isClosed = true
        )
        val snapshot = IctAnalysisSnapshot(
            symbol = "XAUUSD",
            timeframe = " 15M ",
            availability = AnalysisAvailability.READY,
            structureEvents = listOf(
                bosEvent(true, true).copy(
                    timeframe = " 15M ",
                    referencePrice = 2_004.0,
                    candleCloseTimeEpochMillis = candle.timestampMillis
                )
            ),
            liquidityReferences = listOf(
                LiquidityReference(
                    type = LiquidityType.PREVIOUS_HIGH,
                    zone = PriceZone(2_010.0, 2_011.0),
                    timeframe = " 15M ",
                    sourceDescription = "Test reference"
                )
            ),
            evaluatedAtEpochMillis = candle.timestampMillis
        )

        val error = analysisSnapshotValidationError(
            snapshot = snapshot,
            requestedSymbol = "XAUUSD",
            requestedTimeframe = "15m",
            verifiedCandles = listOf(candle),
            nowEpochMillis = candle.timestampMillis
        )

        assertTrue(error == null)
    }

}

package com.aurism.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class IctAnalysisReportFormatterTest {
    @Test
    fun reportIncludesSnapshotEvidenceAndEducationalDisclaimer() {
        val snapshot = IctAnalysisSnapshot(
            symbol = "XAUUSD", timeframe = "4H", availability = AnalysisAvailability.READY,
            structureEvents = listOf(StructureEvent(
                type = StructureEventType.BOS, direction = MarketDirection.BULLISH,
                timeframe = "4H", referencePrice = 2050.25,
                candleCloseTimeEpochMillis = 1_700_000_000_000L,
                closeConfirmed = true, displacementConfirmed = true,
                explanation = "Closed above the confirmed swing with displacement."
            )),
            liquidityReferences = listOf(LiquidityReference(
                type = LiquidityType.PREVIOUS_HIGH, zone = PriceZone(2060.0, 2060.0),
                timeframe = "4H", sourceDescription = "Most recent confirmed swing high."
            )),
            evaluatedAtEpochMillis = 1_700_000_000_000L,
            notes = listOf("Closed-candle evidence only.")
        )
        val report = formatIctAnalysisReport(snapshot, ZoneId.of("UTC"))
        assertTrue(report.contains("XAUUSD · 4H"))
        assertTrue(report.contains("BOS · BULLISH"))
        assertTrue(report.contains("2050.25"))
        assertTrue(report.contains("PREVIOUS_HIGH"))
        assertTrue(report.contains("Closed-candle evidence only."))
        assertTrue(report.contains("Educational observations only"))
        assertFalse(report.contains("BUY"))
        assertFalse(report.contains("SELL"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesToExportUnavailableSnapshot() {
        formatIctAnalysisReport(IctAnalysisSnapshot(
            symbol = "XAUUSD", timeframe = "15m",
            availability = AnalysisAvailability.SOURCE_UNAVAILABLE,
            structureEvents = emptyList(), liquidityReferences = emptyList(),
            evaluatedAtEpochMillis = 1L
        ))
    }
}

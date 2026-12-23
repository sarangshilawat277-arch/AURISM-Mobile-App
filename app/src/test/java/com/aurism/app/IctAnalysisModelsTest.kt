package com.aurism.app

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
}

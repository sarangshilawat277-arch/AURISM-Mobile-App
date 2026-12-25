package com.aurism.app

import java.util.Locale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeframeFreshnessPolicyTest {

    @Test
    fun providesFreshnessWindowForEverySupportedInterval() {
        assertEquals(150_000L, TimeframeFreshnessPolicy.maximumAgeMillis("1m"))
        assertEquals(630_000L, TimeframeFreshnessPolicy.maximumAgeMillis("5m"))
        assertEquals(1_830_000L, TimeframeFreshnessPolicy.maximumAgeMillis("15m"))
        assertEquals(3_630_000L, TimeframeFreshnessPolicy.maximumAgeMillis("30m"))
        assertEquals(7_230_000L, TimeframeFreshnessPolicy.maximumAgeMillis("1H"))
        assertEquals(28_830_000L, TimeframeFreshnessPolicy.maximumAgeMillis("4H"))
        assertEquals(172_830_000L, TimeframeFreshnessPolicy.maximumAgeMillis("1D"))
    }

    @Test
    fun rejectsUnsupportedIntervalsInsteadOfGuessing() {
        assertNull(TimeframeFreshnessPolicy.maximumAgeMillis("2m"))
    }
    @Test
    fun acceptsCandleWithinConfiguredFreshnessWindow() {
        val now = 1_800_000_000_000L
        org.junit.Assert.assertTrue(TimeframeFreshnessPolicy.isFresh(now - 120_000L, now, "1m"))
    }

    @Test
    fun rejectsCandleOlderThanConfiguredFreshnessWindow() {
        val now = 1_800_000_000_000L
        org.junit.Assert.assertFalse(TimeframeFreshnessPolicy.isFresh(now - 200_000L, now, "1m"))
    }

    @Test
    fun rejectsFutureAndInvalidTimestamps() {
        val now = 1_800_000_000_000L
        org.junit.Assert.assertFalse(TimeframeFreshnessPolicy.isFresh(now + 1L, now, "5m"))
        org.junit.Assert.assertFalse(TimeframeFreshnessPolicy.isFresh(0L, now, "5m"))
        org.junit.Assert.assertFalse(TimeframeFreshnessPolicy.isFresh(now, 0L, "5m"))
    }

    @Test
    fun rejectsUnknownTimeframeInsteadOfGuessing() {
        val now = 1_800_000_000_000L
        org.junit.Assert.assertFalse(TimeframeFreshnessPolicy.isFresh(now, now, "2m"))
    }

    @Test
    fun timeframeNormalizationIsLocaleIndependentAndTrimsWhitespace() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals(7_230_000L, TimeframeFreshnessPolicy.maximumAgeMillis(" 1H "))
            assertEquals(28_830_000L, TimeframeFreshnessPolicy.maximumAgeMillis("4H"))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun timeframeMatchingIsCaseInsensitive() {
        val now = 1_800_000_000_000L
        org.junit.Assert.assertTrue(TimeframeFreshnessPolicy.isFresh(now - 100_000L, now, "1H"))
    }

}

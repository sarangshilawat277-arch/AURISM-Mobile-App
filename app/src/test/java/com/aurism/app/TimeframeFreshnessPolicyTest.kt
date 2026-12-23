package com.aurism.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeframeFreshnessPolicyTest {

    @Test
    fun providesFreshnessWindowForEverySupportedInterval() {
        assertEquals(150_000L, TimeframeFreshnessPolicy.maximumAgeMillis("1m"))
        assertEquals(630_000L, TimeframeFreshnessPolicy.maximumAgeMillis("5m"))
        assertEquals(1_830_000L, TimeframeFreshnessPolicy.maximumAgeMillis("15m"))
        assertEquals(7_230_000L, TimeframeFreshnessPolicy.maximumAgeMillis("1H"))
        assertEquals(28_830_000L, TimeframeFreshnessPolicy.maximumAgeMillis("4H"))
        assertEquals(172_830_000L, TimeframeFreshnessPolicy.maximumAgeMillis("1D"))
    }

    @Test
    fun rejectsUnsupportedIntervalsInsteadOfGuessing() {
        assertNull(TimeframeFreshnessPolicy.maximumAgeMillis("2m"))
    }
}

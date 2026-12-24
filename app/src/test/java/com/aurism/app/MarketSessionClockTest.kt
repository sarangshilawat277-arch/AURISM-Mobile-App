package com.aurism.app

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketSessionClockTest {

    @Test
    fun identifiesLondonAndNewYorkOverlapInIndiaTime() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T14:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertEquals(listOf("London", "New York"), snapshot.activeSessions)
        assertEquals(19, snapshot.localTime.hour)
        assertEquals(30, snapshot.localTime.minute)
        assertTrue(snapshot.statusLabel.contains("London + New York"))
    }

    @Test
    fun marksWeekendUsingNewYorkTradingWeek() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-26T15:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(snapshot.isWeekend)
        assertTrue(snapshot.activeSessions.isEmpty())
        assertTrue(snapshot.statusLabel.startsWith("Weekend"))
    }

    @Test
    fun marksFridayEveningClosedAtNewYorkWeekEnd() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-25T22:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(snapshot.isWeekend)
        assertTrue(snapshot.activeSessions.isEmpty())
    }

    @Test
    fun recognizesSundayNewYorkMarketReopening() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-27T22:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertFalse(snapshot.isWeekend)
    }

    @Test
    fun keepsFridayMarketOpenOneMinuteBeforeNewYorkClose() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-25T21:59:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertFalse(snapshot.isWeekend)
    }

    @Test
    fun closesFridayMarketExactlyAtNewYorkFivePm() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-25T22:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(snapshot.isWeekend)
    }

    @Test
    fun keepsSundayMarketClosedOneMinuteBeforeNewYorkReopen() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-27T21:59:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(snapshot.isWeekend)
    }

    @Test
    fun reopensSundayMarketExactlyAtNewYorkFivePm() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-27T22:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertFalse(snapshot.isWeekend)
    }

    @Test
    fun appliesNewYorkDaylightSavingTimeAutomatically() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-03-09T13:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(snapshot.activeSessions.contains("New York"))
    }


    @Test
    fun tokyoSessionOpensAtNineAmLocalTime() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T00:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(snapshot.activeSessions.contains("Tokyo"))
    }

    @Test
    fun tokyoSessionIsClosedAtSixPmLocalTime() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T09:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertFalse(snapshot.activeSessions.contains("Tokyo"))
    }

    @Test
    fun londonSessionOpensAtEightAmLocalTime() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T08:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(snapshot.activeSessions.contains("London"))
    }

    @Test
    fun londonSessionIsClosedAtFivePmLocalTime() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T17:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertFalse(snapshot.activeSessions.contains("London"))
    }

    @Test
    fun newYorkSessionOpensAtEightAmLocalTime() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T13:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(snapshot.activeSessions.contains("New York"))
    }

    @Test
    fun newYorkSessionIsClosedAtFivePmLocalTime() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T22:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertFalse(snapshot.activeSessions.contains("New York"))
    }

    @Test
    fun calculatesNextSessionOpenInDisplayTimezone() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T07:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertNotNull(snapshot.nextSessionOpen)
        assertEquals(13, snapshot.nextSessionOpen!!.hour)
        assertEquals(30, snapshot.nextSessionOpen!!.minute)
        assertTrue(snapshot.nextSessionOpen!!.toInstant().isAfter(Instant.parse("2026-12-22T07:00:00Z")))
    }

    @Test
    fun doesNotMarkSessionActiveAtItsClosingBoundary() {
        val snapshot = MarketSessionClock.snapshot(
            Instant.parse("2026-12-22T17:00:00Z"),
            ZoneId.of("Europe/London")
        )

        assertFalse(snapshot.activeSessions.contains("London"))
    }

    @Test
    fun newYorkOpenTracksSpringDstTransition() {
        val beforeDst = MarketSessionClock.snapshot(
            Instant.parse("2026-03-06T13:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )
        val afterDst = MarketSessionClock.snapshot(
            Instant.parse("2026-03-09T12:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(beforeDst.activeSessions.contains("New York"))
        assertTrue(afterDst.activeSessions.contains("New York"))
    }

    @Test
    fun londonOpenTracksItsDifferentSpringDstTransition() {
        val beforeDst = MarketSessionClock.snapshot(
            Instant.parse("2026-03-27T08:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )
        val afterDst = MarketSessionClock.snapshot(
            Instant.parse("2026-03-30T07:00:00Z"),
            ZoneId.of("Asia/Kolkata")
        )

        assertTrue(beforeDst.activeSessions.contains("London"))
        assertTrue(afterDst.activeSessions.contains("London"))
    }

    @Test
    fun londonAndNewYorkOverlapShiftsAfterUsSpringDstBeforeUkSpringDst() {
        val beforeUsDst = MarketSessionClock.snapshot(
            Instant.parse("2026-03-06T12:30:00Z"),
            ZoneId.of("UTC")
        )
        val betweenDstChanges = MarketSessionClock.snapshot(
            Instant.parse("2026-03-20T12:30:00Z"),
            ZoneId.of("UTC")
        )
        val afterUkDst = MarketSessionClock.snapshot(
            Instant.parse("2026-03-30T12:30:00Z"),
            ZoneId.of("UTC")
        )

        assertFalse(beforeUsDst.activeSessions.contains("New York"))
        assertTrue(beforeUsDst.activeSessions.contains("London"))
        assertTrue(betweenDstChanges.activeSessions.contains("New York"))
        assertTrue(betweenDstChanges.activeSessions.contains("London"))
        assertTrue(afterUkDst.activeSessions.containsAll(listOf("London", "New York")) )
    }

}

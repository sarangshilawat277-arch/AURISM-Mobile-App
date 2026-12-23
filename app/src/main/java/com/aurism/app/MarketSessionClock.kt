package com.aurism.app

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Informational global-session clock for the XAUUSD workspace.
 *
 * These are approximate commonly referenced FX/metal session windows, not
 * official exchange hours or trading signals. ZoneId rules handle daylight
 * saving changes for London and New York automatically.
 */
data class MarketSessionDefinition(
    val name: String,
    val zoneId: ZoneId,
    val opensAt: LocalTime,
    val closesAt: LocalTime
)

data class MarketSessionSnapshot(
    val displayZone: ZoneId,
    val localTime: ZonedDateTime,
    val activeSessions: List<String>,
    val nextSessionOpen: ZonedDateTime?,
    val weekdayMarketDay: Boolean
) {
    val isWeekend: Boolean get() = !weekdayMarketDay
    val statusLabel: String
        get() = when {
            isWeekend -> "Weekend · major FX sessions closed"
            activeSessions.isEmpty() -> "Between major sessions"
            else -> "Active · ${activeSessions.joinToString(" + ")}"
        }
}

object MarketSessionClock {
    val sessions = listOf(
        MarketSessionDefinition("Tokyo", ZoneId.of("Asia/Tokyo"), LocalTime.of(9, 0), LocalTime.of(18, 0)),
        MarketSessionDefinition("London", ZoneId.of("Europe/London"), LocalTime.of(8, 0), LocalTime.of(17, 0)),
        MarketSessionDefinition("New York", ZoneId.of("America/New_York"), LocalTime.of(8, 0), LocalTime.of(17, 0))
    )

    private val weekdays = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
    )

    fun snapshot(
        now: Instant,
        displayZone: ZoneId = ZoneId.systemDefault()
    ): MarketSessionSnapshot {
        val localNow = now.atZone(displayZone)
        val marketWeekOpen = isMarketWeekOpen(now)
        val active = if (!marketWeekOpen) emptyList() else sessions.filter { session ->
            val sessionNow = now.atZone(session.zoneId)
            sessionNow.dayOfWeek in weekdays &&
                !sessionNow.toLocalTime().isBefore(session.opensAt) &&
                sessionNow.toLocalTime().isBefore(session.closesAt)
        }.map { it.name }

        val nextOpen = sessions
            .mapNotNull { nextOpenFor(it, now) }
            .minByOrNull { it.toInstant() }
            ?.withZoneSameInstant(displayZone)

        return MarketSessionSnapshot(
            displayZone = displayZone,
            localTime = localNow,
            activeSessions = active,
            nextSessionOpen = nextOpen,
            weekdayMarketDay = marketWeekOpen
        )
    }

    /**
     * Approximate FX trading week: Sunday 17:00 through Friday 17:00
     * New York time. This avoids showing "weekend" during Sunday reopening
     * and avoids treating Friday evening as an open market day.
     */
    private fun isMarketWeekOpen(now: Instant): Boolean {
        val newYork = now.atZone(ZoneId.of("America/New_York"))
        val localTime = newYork.toLocalTime()
        return when (newYork.dayOfWeek) {
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY -> true
            DayOfWeek.FRIDAY -> localTime.isBefore(LocalTime.of(17, 0))
            DayOfWeek.SUNDAY -> !localTime.isBefore(LocalTime.of(17, 0))
            DayOfWeek.SATURDAY -> false
        }
    }

    private fun nextOpenFor(session: MarketSessionDefinition, now: Instant): ZonedDateTime? {
        val localDate = now.atZone(session.zoneId).toLocalDate()
        return (0L..7L)
            .asSequence()
            .map { localDate.plusDays(it) }
            .filter { it.dayOfWeek in weekdays }
            .map { ZonedDateTime.of(it, session.opensAt, session.zoneId) }
            .firstOrNull { it.toInstant().isAfter(now) }
    }
}

package com.aurism.app

import java.util.Locale

/**
 * Freshness windows for the supported chart intervals.
 *
 * The provider adapter must normalize Candle.timestampMillis to the candle's
 * close timestamp. A two-interval window tolerates normal polling delays while
 * still rejecting old data. Unknown intervals are rejected rather than guessed.
 */
object TimeframeFreshnessPolicy {
    private const val GRACE_MILLIS = 30_000L

    private val intervalMillis = mapOf(
        "1m" to 60_000L,
        "5m" to 5 * 60_000L,
        "15m" to 15 * 60_000L,
        "30m" to 30 * 60_000L,
        "1h" to 60 * 60_000L,
        "4h" to 4 * 60 * 60_000L,
        "1d" to 24 * 60 * 60_000L
    )

    /**
     * Returns whether a cached candle close is recent enough to display as
     * current chart context. Unknown intervals, invalid timestamps and future
     * timestamps fail closed.
     */
    fun isFresh(
        latestCandleTimestampMillis: Long,
        nowEpochMillis: Long,
        timeframe: String
    ): Boolean {
        val maximumAge = maximumAgeMillis(timeframe) ?: return false
        if (latestCandleTimestampMillis <= 0L || nowEpochMillis <= 0L) return false
        if (latestCandleTimestampMillis > nowEpochMillis) return false
        return nowEpochMillis - latestCandleTimestampMillis <= maximumAge
    }

    fun maximumAgeMillis(timeframe: String): Long? =
        intervalMillis[timeframe.trim().lowercase(Locale.ROOT)]?.let { it * 2 + GRACE_MILLIS }
}

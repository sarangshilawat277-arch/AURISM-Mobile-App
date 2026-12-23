package com.aurism.app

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
        "1h" to 60 * 60_000L,
        "4h" to 4 * 60 * 60_000L,
        "1d" to 24 * 60 * 60_000L
    )

    fun maximumAgeMillis(timeframe: String): Long? =
        intervalMillis[timeframe.lowercase()]?.let { it * 2 + GRACE_MILLIS }
}

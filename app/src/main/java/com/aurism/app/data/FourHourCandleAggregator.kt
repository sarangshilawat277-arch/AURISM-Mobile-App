package com.aurism.app.data

/**
 * Builds UTC-aligned 4H candles from provider-supplied, closed 1H candles.
 *
 * Candle.timestampMillis is the source candle CLOSE timestamp. A complete
 * 4H bucket must contain exactly the four expected 1H close timestamps.
 * Partial edge buckets and buckets with missing hours are omitted; no prices
 * or candles are synthesized. The output timestamp is the 4H close timestamp.
 */
data class FourHourAggregationResult(
    val candles: List<Candle>,
    val skippedIncompleteBuckets: Int
)

object FourHourCandleAggregator {
    private const val HOUR_MILLIS = 60L * 60L * 1_000L
    private const val FOUR_HOURS_MILLIS = 4L * HOUR_MILLIS

    fun aggregate(hourlyCandles: List<Candle>): FourHourAggregationResult {
        require(hourlyCandles.isNotEmpty()) { "At least one 1H candle is required" }

        val validationErrors = MarketDataValidator.validateCandles(hourlyCandles)
        require(validationErrors.isEmpty()) {
            "Invalid 1H candles: ${validationErrors.first()}"
        }
        require(hourlyCandles.all { it.isClosed }) {
            "Only provider-confirmed closed 1H candles can be aggregated"
        }

        val buckets = hourlyCandles.groupBy { candle ->
            // Timestamps identify candle closes. Subtract one millisecond so
            // a candle closing exactly at 04:00 belongs to the 00:00–04:00 bucket.
            ((candle.timestampMillis - 1L) / FOUR_HOURS_MILLIS) * FOUR_HOURS_MILLIS
        }

        var skipped = 0
        val result = buckets.toSortedMap().mapNotNull { (bucketStart, candles) ->
            val expectedCloses = (1L..4L).map { bucketStart + it * HOUR_MILLIS }
            val byClose = candles.associateBy { it.timestampMillis }
            if (candles.size != 4 || expectedCloses.any { it !in byClose }) {
                skipped++
                return@mapNotNull null
            }

            val ordered = expectedCloses.map { requireNotNull(byClose[it]) }
            Candle(
                timestampMillis = bucketStart + FOUR_HOURS_MILLIS,
                open = ordered.first().open,
                high = ordered.maxOf { it.high },
                low = ordered.minOf { it.low },
                close = ordered.last().close,
                volume = if (ordered.all { it.volume != null }) ordered.sumOf { it.volume!! } else null,
                isClosed = true
            )
        }

        return FourHourAggregationResult(
            candles = result,
            skippedIncompleteBuckets = skipped
        )
    }
}

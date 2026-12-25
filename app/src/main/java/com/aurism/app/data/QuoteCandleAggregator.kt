package com.aurism.app.data

/**
 * Converts validated provider quote events into time-bucketed OHLC candles.
 *
 * Buckets are aligned to UTC epoch boundaries. `Candle.timestampMillis` is
 * consistently the candle close timestamp (bucket start + interval). Missing
 * intervals are never filled with synthetic candles. A candle becomes closed
 * only when a later provider quote proves that its interval has ended.
 *
 * Use one instance per symbol/timeframe and call it from a single collector.
 */
data class QuoteCandleUpdate(
    val accepted: Boolean,
    val completedCandles: List<Candle>,
    val currentCandle: Candle?,
    val rejectionReason: String? = null
)

class QuoteCandleAggregator(
    private val symbol: String,
    timeframe: String
) {
    private val intervalMillis = timeframe.toIntervalMillis()
    private var current: Candle? = null
    private var currentBucketStartMillis: Long? = null
    private var lastQuoteTimestampMillis: Long? = null

    init {
        require(symbol.isNotBlank()) { "Symbol is required" }
    }

    fun accept(quote: MarketQuote): QuoteCandleUpdate {
        if (!quote.symbol.equals(symbol, ignoreCase = true)) {
            return rejected("Quote instrument does not match aggregator")
        }
        val validationErrors = MarketDataValidator.validateQuote(quote)
        if (validationErrors.isNotEmpty()) {
            return rejected(validationErrors.joinToString())
        }
        val previousTimestamp = lastQuoteTimestampMillis
        if (previousTimestamp != null && quote.timestampMillis <= previousTimestamp) {
            return rejected("Quote timestamp is not later than the previous update")
        }

        val price = quote.last ?: when {
            quote.bid != null && quote.ask != null ->
                quote.bid + (quote.ask - quote.bid) / 2.0
            quote.bid != null -> quote.bid
            else -> quote.ask!!
        }
        val bucketStart = (quote.timestampMillis / intervalMillis) * intervalMillis
        if (bucketStart > Long.MAX_VALUE - intervalMillis) {
            return rejected("Quote timestamp cannot be represented as a candle close timestamp")
        }
        val completed = mutableListOf<Candle>()
        val active = current
        val activeBucketStart = currentBucketStartMillis

        when {
            active == null -> {
                current = newCandle(bucketStart, price)
                currentBucketStartMillis = bucketStart
            }
            bucketStart == activeBucketStart -> current = active.copy(
                high = maxOf(active.high, price),
                low = minOf(active.low, price),
                close = price
            )
            bucketStart > requireNotNull(activeBucketStart) -> {
                completed += active.copy(isClosed = true)
                current = newCandle(bucketStart, price)
                currentBucketStartMillis = bucketStart
            }
            else -> return rejected("Quote belongs to an earlier candle interval")
        }

        lastQuoteTimestampMillis = quote.timestampMillis
        return QuoteCandleUpdate(
            accepted = true,
            completedCandles = completed,
            currentCandle = current
        )
    }

    fun currentCandle(): Candle? = current

    fun reset() {
        current = null
        currentBucketStartMillis = null
        lastQuoteTimestampMillis = null
    }

    private fun newCandle(bucketStartMillis: Long, price: Double) = Candle(
        timestampMillis = Math.addExact(bucketStartMillis, intervalMillis),
        open = price,
        high = price,
        low = price,
        close = price,
        isClosed = false
    )

    private fun rejected(reason: String) = QuoteCandleUpdate(
        accepted = false,
        completedCandles = emptyList(),
        currentCandle = current,
        rejectionReason = reason
    )

    private fun String.toIntervalMillis(): Long = when (uppercase()) {
        "1M" -> 60_000L
        "5M" -> 5 * 60_000L
        "15M" -> 15 * 60_000L
        "30M" -> 30 * 60_000L
        "1H" -> 60 * 60_000L
        "4H" -> 4 * 60 * 60_000L
        "1D" -> 24 * 60 * 60_000L
        else -> throw IllegalArgumentException("Unsupported timeframe: $this")
    }
}

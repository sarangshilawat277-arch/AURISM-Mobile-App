package com.aurism.app.data

/**
 * Validates provider payloads before they are passed to charting or analysis.
 * This prevents malformed/stale provider responses from being presented as
 * trustworthy market information.
 */
object MarketDataValidator {

    fun validateQuote(quote: MarketQuote): List<String> = buildList {
        if (quote.symbol.isBlank()) add("Quote symbol is missing")
        if (quote.source.isBlank()) add("Quote source is missing")
        if (quote.timestampMillis <= 0L) add("Quote timestamp is invalid")

        val bid = quote.bid
        val ask = quote.ask
        val last = quote.last

        if (bid != null && (!bid.isFinite() || bid <= 0.0)) {
            add("Bid must be a finite positive price")
        }
        if (ask != null && (!ask.isFinite() || ask <= 0.0)) {
            add("Ask must be a finite positive price")
        }
        if (last != null && (!last.isFinite() || last <= 0.0)) {
            add("Last price must be a finite positive price")
        }
        if (bid != null && ask != null &&
            bid.isFinite() && ask.isFinite() && bid > ask
        ) {
            add("Bid cannot be greater than ask")
        }
        if (bid == null && ask == null && last == null) {
            add("Quote contains no usable price")
        }
    }

    /**
     * Rejects quotes that are too old or implausibly ahead of the device clock.
     * The clock and thresholds are parameters so provider-specific policies can
     * be tested deterministically and adjusted without changing the data model.
     */
    fun validateQuoteFreshness(
        quote: MarketQuote,
        nowMillis: Long,
        maxAgeMillis: Long = 60_000L,
        allowedFutureSkewMillis: Long = 5_000L
    ): List<String> = buildList {
        require(nowMillis > 0L) { "Current time must be positive" }
        require(maxAgeMillis > 0L) { "Maximum quote age must be positive" }
        require(allowedFutureSkewMillis >= 0L) { "Future clock skew cannot be negative" }

        // Reject invalid timestamps before arithmetic. In particular, subtracting
        // Long.MIN_VALUE from a positive clock value can overflow and look fresh.
        if (quote.timestampMillis <= 0L) {
            add("Quote timestamp is invalid")
            return@buildList
        }

        // Compare differences instead of adding tolerances to the clock value;
        // addition can overflow near the Long timestamp boundary.
        if (quote.timestampMillis > nowMillis &&
            quote.timestampMillis - nowMillis > allowedFutureSkewMillis
        ) {
            add("Quote timestamp is ahead of the current time")
        } else if (quote.timestampMillis <= nowMillis &&
            nowMillis - quote.timestampMillis > maxAgeMillis
        ) {
            add("Quote is stale")
        }
    }

    fun validateCandles(candles: List<Candle>): List<String> = buildList {
        if (candles.isEmpty()) {
            add("Candle series is empty")
            return@buildList
        }

        var previousTimestamp = Long.MIN_VALUE
        candles.forEachIndexed { index, candle ->
            val prefix = "Candle $index"

            if (candle.timestampMillis <= 0L) {
                add("$prefix has an invalid timestamp")
            }
            if (candle.timestampMillis <= previousTimestamp) {
                add("$prefix is not strictly later than the previous candle")
            }
            previousTimestamp = candle.timestampMillis

            val prices = listOf(candle.open, candle.high, candle.low, candle.close)
            if (prices.any { !it.isFinite() || it <= 0.0 }) {
                add("$prefix contains a non-finite or non-positive OHLC price")
            } else {
                if (candle.high < maxOf(candle.open, candle.close, candle.low)) {
                    add("$prefix high is below another OHLC value")
                }
                if (candle.low > minOf(candle.open, candle.close, candle.high)) {
                    add("$prefix low is above another OHLC value")
                }
            }

            val volume = candle.volume
            if (volume != null && (!volume.isFinite() || volume < 0.0)) {
                add("$prefix has invalid volume")
            }
        }
    }

    fun isQuoteValid(quote: MarketQuote): Boolean = validateQuote(quote).isEmpty()

    fun areCandlesValid(candles: List<Candle>): Boolean =
        validateCandles(candles).isEmpty()
}

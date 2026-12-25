package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Read-only XAUS indicative XAU/USD adapter.
 *
 * Spot is an indicative mid-market reference, not a broker quote. The chart
 * endpoint supplies genuine OHLC points, but does not publish a documented
 * provider-confirmed close flag or clear timestamp-boundary contract. Chart
 * points are therefore exposed only as UNCONFIRMED previews (isClosed=false):
 * they may be rendered, but must never enter ICT calculations or 4H aggregation.
 */
class XausMarketDataRepository : MarketDataRepository {

    override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> {
        if (!symbol.equals("XAUUSD", ignoreCase = true)) {
            return MarketDataResult.Unavailable("XAUS adapter currently supports XAUUSD only")
        }
        return try {
            withContext(Dispatchers.IO) {
                val payload = requestJson("https://xaus.com/api/v1/spot?compact=1")
                parseSpot(payload, System.currentTimeMillis())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (unavailable: XausUnavailableException) {
            MarketDataResult.Unavailable(unavailable.message ?: "XAUS reference data is unavailable")
        } catch (error: Exception) {
            MarketDataResult.Failure(error.message?.take(180) ?: "XAUS reference-price request failed")
        }
    }

    override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> {
        if (!request.symbol.equals("XAUUSD", ignoreCase = true)) {
            return MarketDataResult.Unavailable("XAUS chart adapter currently supports XAUUSD only")
        }
        val mapping = chartIntervalAndRange(request.timeframe)
            ?: return MarketDataResult.Unavailable(
                "XAUS does not document a confirmed-close H4 feed; 4H candles remain disabled"
            )
        if (request.limit !in 1..1_000) {
            return MarketDataResult.Failure("Requested candle limit must be between 1 and 1000")
        }

        return try {
            withContext(Dispatchers.IO) {
                val (interval, range) = mapping
                val endpoint = "https://xaus.com/api/v1/chart?symbol=xau&range=$range&interval=$interval"
                parseChart(requestJson(endpoint), request, System.currentTimeMillis())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (unavailable: XausUnavailableException) {
            MarketDataResult.Unavailable(unavailable.message ?: "XAUS chart data is unavailable")
        } catch (error: Exception) {
            MarketDataResult.Failure(error.message?.take(180) ?: "XAUS chart-candle request failed")
        }
    }

    internal fun parseChart(
        payload: JSONObject,
        request: CandleRequest,
        nowMillis: Long
    ): MarketDataResult<List<Candle>> {
        val mapping = chartIntervalAndRange(request.timeframe)
            ?: return MarketDataResult.Unavailable("Unsupported or unverified XAUS candle timeframe")
        val dataState = payload.optJSONObject("data_state")
            ?: return MarketDataResult.Failure("XAUS chart response is missing data_state")
        val status = dataState.optString("status", "unavailable")
        if (status != "fresh") {
            return MarketDataResult.Unavailable("XAUS chart data state is $status")
        }

        val responseTime = parseTimestamp(payload.optString("updated_at"))
            ?: return MarketDataResult.Failure("XAUS chart response is missing updated_at")
        val maximumAge = if (mapping.first == "1d") DAILY_MAX_RESPONSE_AGE_MILLIS
            else INTRADAY_MAX_RESPONSE_AGE_MILLIS
        val timestampInvalidOrStale = if (responseTime > nowMillis) {
            responseTime - nowMillis > ALLOWED_FUTURE_SKEW_MILLIS
        } else {
            nowMillis - responseTime > maximumAge
        }
        if (timestampInvalidOrStale) {
            return MarketDataResult.Unavailable("XAUS chart response is stale or has an invalid timestamp")
        }

        val points = payload.optJSONArray("points")
            ?: return MarketDataResult.Failure("XAUS chart response is missing OHLC points")
        if (points.length() == 0) {
            return MarketDataResult.Unavailable("XAUS returned no OHLC points for " + request.timeframe)
        }
        val candles = try {
            parsePoints(points)
        } catch (invalidPoint: IllegalArgumentException) {
            return MarketDataResult.Failure(
                "XAUS chart data rejected: " + (invalidPoint.message ?: "malformed OHLC point")
            )
        }
        val validationErrors = MarketDataValidator.validateCandles(candles)
        if (validationErrors.isNotEmpty()) {
            return MarketDataResult.Failure("XAUS chart data rejected: " + validationErrors.first())
        }

        // XAUS documents t as Unix seconds but not a confirmed candle
        // open/close convention. Preserve the supplied epoch for display and
        // explicitly withhold close confirmation for every point.
        return MarketDataResult.Success(candles.takeLast(request.limit).map { it.copy(isClosed = false) })
    }

    private fun parsePoints(points: JSONArray): List<Candle> = buildList {
        for (index in 0 until points.length()) {
            val point = points.optJSONObject(index)
                ?: throw IllegalArgumentException("point $index is not a JSON object")
            val seconds = point.optLong("t", 0L)
            val open = point.optDouble("o", Double.NaN)
            val high = point.optDouble("h", Double.NaN)
            val low = point.optDouble("l", Double.NaN)
            val close = point.optDouble("c", Double.NaN)
            val volume = if (point.has("v") && !point.isNull("v")) {
                point.optDouble("v", Double.NaN)
            } else null

            require(seconds > 0L && seconds <= Long.MAX_VALUE / 1_000L) {
                "point $index has an invalid Unix timestamp"
            }
            add(
                Candle(
                    timestampMillis = seconds * 1_000L,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = volume,
                    isClosed = false
                )
            )
        }
    }

    internal fun chartIntervalAndRange(timeframe: String): Pair<String, String>? =
        when (timeframe.trim().uppercase()) {
            "1M" -> "1m" to "1d"
            "5M" -> "5m" to "5d"
            "15M" -> "15m" to "5d"
            "30M" -> "30m" to "1mo"
            "1H" -> "1h" to "3mo"
            "1D" -> "1d" to "2y"
            "4H" -> null
            else -> null
        }

    private fun requestJson(endpoint: String): JSONObject {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "AURISM-Android/0.1")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                if (status == 429) {
                    throw XausUnavailableException("XAUS rate limit reached; waiting before the next refresh")
                }
                if (status == 503) {
                    throw XausUnavailableException("XAUS currently has no available gold reference data")
                }
                throw IllegalStateException("XAUS returned HTTP $status")
            }
            if (body.isBlank()) throw IllegalStateException("XAUS returned an empty response")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseSpot(payload: JSONObject, nowMillis: Long): MarketDataResult<MarketQuote> {
        val dataState = payload.optJSONObject("data_state")
            ?: return MarketDataResult.Failure("XAUS response is missing data_state")
        val state = dataState.optString("status", "unavailable")
        if (state != "fresh") {
            return MarketDataResult.Unavailable("XAUS reports reference data state: $state")
        }

        val price = payload.optDouble("spot_usd_oz", Double.NaN)
        if (!price.isFinite() || price <= 0.0) {
            return MarketDataResult.Failure("XAUS returned an invalid XAU/USD reference price")
        }

        val priceTimestamp = parseTimestamp(
            payload.optString("price_as_of").ifBlank { dataState.optString("as_of") }
        ) ?: return MarketDataResult.Failure("XAUS response is missing a valid quote timestamp")

        val responseTimestamp = parseTimestamp(payload.optString("updated_at"))
            ?: return MarketDataResult.Failure("XAUS response is missing a valid updated_at timestamp")
        if (!isFreshTimestamp(responseTimestamp, nowMillis) ||
            !isFreshTimestamp(priceTimestamp, nowMillis)
        ) {
            return MarketDataResult.Unavailable("XAUS response or quote timestamp is stale or invalid")
        }

        return MarketDataResult.Success(
            MarketQuote(
                symbol = "XAUUSD",
                bid = null,
                ask = null,
                last = price,
                timestampMillis = priceTimestamp,
                source = "XAUS indicative reference"
            )
        )
    }

    private fun isFreshTimestamp(timestampMillis: Long, nowMillis: Long): Boolean {
        if (nowMillis <= 0L || timestampMillis <= 0L) return false
        return if (timestampMillis > nowMillis) {
            timestampMillis - nowMillis <= ALLOWED_FUTURE_SKEW_MILLIS
        } else {
            nowMillis - timestampMillis <= MAX_RESPONSE_AGE_MILLIS
        }
    }

    private class XausUnavailableException(message: String) : Exception(message)

    private fun parseTimestamp(value: String): Long? =
        try {
            Instant.parse(value).toEpochMilli()
        } catch (_: Exception) {
            null
        }

    private companion object {
        const val MAX_RESPONSE_AGE_MILLIS = 120_000L
        const val INTRADAY_MAX_RESPONSE_AGE_MILLIS = 5 * 60_000L
        const val DAILY_MAX_RESPONSE_AGE_MILLIS = 2 * 60 * 60_000L
        const val ALLOWED_FUTURE_SKEW_MILLIS = 5_000L
    }
}

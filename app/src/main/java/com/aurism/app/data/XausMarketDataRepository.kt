package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Read-only XAUS indicative XAU/USD reference-price adapter.
 *
 * XAUS spot updates about every 30 seconds while the market is open.
 * Its prices are indicative mid-market references, not broker quotes.
 * The chart endpoint is deliberately not mapped to Candle until XAUS
 * documents candle timestamp boundaries and confirmed-close semantics.
 */
class XausMarketDataRepository : MarketDataRepository {

    override suspend fun getQuote(symbol: String): MarketDataResult<MarketQuote> {
        if (!symbol.equals("XAUUSD", ignoreCase = true)) {
            return MarketDataResult.Unavailable("XAUS adapter currently supports XAUUSD only")
        }
        return try {
            withContext(Dispatchers.IO) {
                val payload = requestJson("https://xaus.com/api/v1/spot?compact=1")
                parseSpot(payload)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (unavailable: XausUnavailableException) {
            MarketDataResult.Unavailable(unavailable.message ?: "XAUS reference data is unavailable")
        } catch (error: Exception) {
            MarketDataResult.Failure(
                error.message?.take(180) ?: "XAUS reference-price request failed"
            )
        }
    }

    override suspend fun getCandles(request: CandleRequest): MarketDataResult<List<Candle>> =
        MarketDataResult.Unavailable(
            "XAUS chart candle time boundaries and confirmed-close semantics need provider confirmation"
        )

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
                    throw XausUnavailableException("XAUS currently has no available gold reference price")
                }
                throw IllegalStateException("XAUS returned HTTP $status")
            }
            if (body.isBlank()) throw IllegalStateException("XAUS returned an empty response")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseSpot(payload: JSONObject): MarketDataResult<MarketQuote> {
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
        if (System.currentTimeMillis() - responseTimestamp > MAX_RESPONSE_AGE_MILLIS) {
            return MarketDataResult.Unavailable("XAUS response is too old; waiting for a fresh update")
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

    private class XausUnavailableException(message: String) : Exception(message)

    private fun parseTimestamp(value: String): Long? =
        try {
            Instant.parse(value).toEpochMilli()
        } catch (_: Exception) {
            null
        }

    private companion object {
        const val MAX_RESPONSE_AGE_MILLIS = 120_000L
    }
}

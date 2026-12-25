package com.aurism.app.data

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class XausMarketDataRepositoryTest {

    @Test
    fun rejectsUnsupportedSymbolsWithoutRequestingAQuote() = runBlocking {
        val result = XausMarketDataRepository().getQuote("EURUSD")
        assertTrue(result is MarketDataResult.Unavailable)
    }

    @Test
    fun parsesFreshIndicativeSpotQuote() {
        val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val payload = JSONObject()
            .put("spot_usd_oz", 4303.25)
            .put("price_as_of", "2026-12-24T11:59:45Z")
            .put("updated_at", "2026-12-24T12:00:00Z")
            .put("data_state", JSONObject().put("status", "fresh"))

        val result = XausMarketDataRepository().parseSpot(payload, now)

        assertTrue(result is MarketDataResult.Success)
        assertEquals(4303.25, (result as MarketDataResult.Success).value.last!!, 0.0)
    }

    @Test
    fun rejectsStaleSpotResponseTimestamp() {
        val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val payload = JSONObject()
            .put("spot_usd_oz", 4303.25)
            .put("price_as_of", "2026-12-24T11:59:45Z")
            .put("updated_at", "2026-12-24T11:57:59Z")
            .put("data_state", JSONObject().put("status", "fresh"))

        val result = XausMarketDataRepository().parseSpot(payload, now)

        assertTrue(result is MarketDataResult.Unavailable)
    }

    @Test
    fun rejectsSpotTimestampTooFarInFuture() {
        val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val payload = JSONObject()
            .put("spot_usd_oz", 4303.25)
            .put("price_as_of", "2026-12-24T12:00:06Z")
            .put("updated_at", "2026-12-24T12:00:00Z")
            .put("data_state", JSONObject().put("status", "fresh"))

        val result = XausMarketDataRepository().parseSpot(payload, now)

        assertTrue(result is MarketDataResult.Unavailable)
    }

    @Test
    fun parsesGenuineProviderOhlcAsUnconfirmedPreview() {
        val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val pointTime = Instant.parse("2026-12-24T11:45:00Z").epochSecond
        val payload = JSONObject()
            .put("updated_at", "2026-12-24T12:00:00Z")
            .put("data_state", JSONObject().put("status", "fresh"))
            .put(
                "points",
                JSONArray().put(
                    JSONObject()
                        .put("t", pointTime)
                        .put("o", 4300.0)
                        .put("h", 4305.0)
                        .put("l", 4298.0)
                        .put("c", 4303.0)
                        .put("v", 12.0)
                )
            )

        val result = XausMarketDataRepository().parseChart(
            payload,
            CandleRequest("XAUUSD", "15m", 50),
            now
        )

        assertTrue(result is MarketDataResult.Success)
        val candle = (result as MarketDataResult.Success).value.single()
        assertEquals(pointTime * 1_000L, candle.timestampMillis)
        assertEquals(4300.0, candle.open, 0.0)
        assertEquals(4305.0, candle.high, 0.0)
        assertEquals(4298.0, candle.low, 0.0)
        assertEquals(4303.0, candle.close, 0.0)
        assertFalse("XAUS does not document a confirmed-close flag", candle.isClosed)
    }

    @Test
    fun rejectsStaleChartResponse() {
        val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val stalePayload = JSONObject()
            .put("updated_at", "2026-12-24T11:54:59Z")
            .put("data_state", JSONObject().put("status", "fresh"))
            .put("points", JSONArray().put(
                JSONObject().put("t", 1_798_117_500L).put("o", 4300.0)
                    .put("h", 4305.0).put("l", 4298.0).put("c", 4303.0)
            ))

        val result = XausMarketDataRepository().parseChart(
            stalePayload, CandleRequest("XAUUSD", "15m", 50), now
        )

        assertTrue(result is MarketDataResult.Unavailable)
    }

    @Test
    fun rejectsChartResponseTooFarInFuture() {
        val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val futurePayload = JSONObject()
            .put("updated_at", "2026-12-24T12:00:06Z")
            .put("data_state", JSONObject().put("status", "fresh"))
            .put("points", JSONArray().put(
                JSONObject().put("t", 1_798_117_500L).put("o", 4300.0)
                    .put("h", 4305.0).put("l", 4298.0).put("c", 4303.0)
            ))

        val result = XausMarketDataRepository().parseChart(
            futurePayload, CandleRequest("XAUUSD", "15m", 50), now
        )

        assertTrue(result is MarketDataResult.Unavailable)
    }

    @Test
    fun rejectsOutOfOrderProviderPointsInsteadOfReorderingThem() {
        val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val earlier = Instant.parse("2026-12-24T11:30:00Z").epochSecond
        val later = Instant.parse("2026-12-24T11:45:00Z").epochSecond
        fun point(timestamp: Long) = JSONObject()
            .put("t", timestamp).put("o", 4300.0).put("h", 4305.0)
            .put("l", 4298.0).put("c", 4303.0)

        val payload = JSONObject()
            .put("updated_at", "2026-12-24T12:00:00Z")
            .put("data_state", JSONObject().put("status", "fresh"))
            .put("points", JSONArray().put(point(later)).put(point(earlier)))

        val result = XausMarketDataRepository().parseChart(
            payload, CandleRequest("XAUUSD", "15m", 50), now
        )

        assertTrue(result is MarketDataResult.Failure)
    }

    @Test
    fun rejectsMalformedProviderPointInsteadOfSilentlyDroppingIt() {
        val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val timestamp = Instant.parse("2026-12-24T11:45:00Z").epochSecond
        val validPoint = JSONObject()
            .put("t", timestamp).put("o", 4300.0).put("h", 4305.0)
            .put("l", 4298.0).put("c", 4303.0)
        val payload = JSONObject()
            .put("updated_at", "2026-12-24T12:00:00Z")
            .put("data_state", JSONObject().put("status", "fresh"))
            .put("points", JSONArray().put(validPoint).put("malformed"))

        val result = XausMarketDataRepository().parseChart(
            payload, CandleRequest("XAUUSD", "15m", 50), now
        )

        assertTrue(result is MarketDataResult.Failure)
    }

    @Test
    fun mapsEveryDocumentedXausPreviewIntervalToItsProviderIntervalAndRange() {
        val repository = XausMarketDataRepository()

        assertEquals("1m" to "1d", repository.chartIntervalAndRange("1m"))
        assertEquals("5m" to "5d", repository.chartIntervalAndRange("5m"))
        assertEquals("15m" to "5d", repository.chartIntervalAndRange("15m"))
        assertEquals("30m" to "1mo", repository.chartIntervalAndRange("30m"))
        assertEquals("1h" to "3mo", repository.chartIntervalAndRange("1H"))
        assertEquals("1d" to "2y", repository.chartIntervalAndRange("1D"))
    }

    @Test
    fun rejectsFourHourAndUnknownIntervalsAtTheProviderMappingBoundary() {
        val repository = XausMarketDataRepository()

        assertEquals(null, repository.chartIntervalAndRange("4H"))
        assertEquals(null, repository.chartIntervalAndRange("2H"))
        assertEquals(null, repository.chartIntervalAndRange(""))
    }

    @Test
    fun doesNotTreatUnconfirmedXausH1DataAsAConfirmedFourHourFeed() = runBlocking {
        val result = XausMarketDataRepository().getCandles(
            CandleRequest(symbol = "XAUUSD", timeframe = "4H", limit = 100)
        )
        assertTrue(result is MarketDataResult.Unavailable)
    }
}

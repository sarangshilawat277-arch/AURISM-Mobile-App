package com.aurism.app.data

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingMarketWorkspaceTest {
    @Test
    fun composesValidatedQuotesIntoChartAndClosedAnalysisCandles() = runBlocking {
        val workspace = StreamingMarketWorkspace(
            pipeline = StreamingCandlePipeline(
                MarketQuoteStreamMonitor(nowMillis = { 300_000L }, maxAgeMillis = 300_000L)
            )
        )
        val repository = repository(
            success(100_000L, 2000.0),
            success(110_000L, 2002.0),
            success(160_000L, 2001.0)
        )

        val snapshots = workspace.observe(repository, "XAUUSD", "1m").toList()
        val latest = snapshots.last()

        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, latest.status)
        assertEquals(listOf(120_000L, 180_000L), latest.chartCandles.map { it.timestampMillis })
        assertEquals(listOf(120_000L), latest.analysisCandles.map { it.timestampMillis })
        assertTrue(latest.analysisCandles.all { it.isClosed })
        assertFalse(latest.formingCandle!!.isClosed)
    }

    @Test
    fun rejectsInvalidQuoteAndRetainsLastVerifiedWorkspace() = runBlocking {
        val workspace = StreamingMarketWorkspace(
            pipeline = StreamingCandlePipeline(
                MarketQuoteStreamMonitor(nowMillis = { 300_000L }, maxAgeMillis = 300_000L)
            )
        )
        val repository = repository(
            success(100_000L, 2000.0),
            MarketDataResult.Success(
                MarketQuote("XAUUSD", 1999.0, 2001.0, Double.NaN, 110_000L, "test")
            )
        )

        val latest = workspace.observe(repository, "XAUUSD", "1m").toList().last()

        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, latest.status)
        assertEquals(listOf(120_000L), latest.chartCandles.map { it.timestampMillis })
        assertTrue(latest.analysisCandles.isEmpty())
        assertFalse(latest.formingCandle!!.isClosed)
    }

    private fun repository(vararg events: MarketDataResult<MarketQuote>) =
        object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = events.toList().asFlow()
        }

    private fun success(timestamp: Long, price: Double) =
        MarketDataResult.Success(
            MarketQuote("XAUUSD", 1999.9, 2000.1, price, timestamp, "test-provider")
        )
    @Test
    fun resetClearsChartAndAnalysisHistory() = runBlocking {
        val workspace = StreamingMarketWorkspace(
            pipeline = StreamingCandlePipeline(
                MarketQuoteStreamMonitor(nowMillis = { 300_000L }, maxAgeMillis = 300_000L)
            )
        )
        val repository = repository(
            success(100_000L, 2000.0),
            success(160_000L, 2001.0)
        )

        workspace.observe(repository, "XAUUSD", "1m").toList()
        assertTrue(workspace.snapshot().chartCandles.isNotEmpty())

        workspace.reset()

        val reset = workspace.snapshot()
        assertTrue(reset.chartCandles.isEmpty())
        assertTrue(reset.analysisCandles.isEmpty())
        assertEquals(null, reset.formingCandle)
    }


    @Test
    fun reconnectInsideSameBucketPreservesObservedRangeAcrossWorkspace() = runBlocking {
        val workspace = StreamingMarketWorkspace(
            pipeline = StreamingCandlePipeline(
                MarketQuoteStreamMonitor(nowMillis = { 300_000L }, maxAgeMillis = 300_000L)
            )
        )

        val firstConnection = repository(
            success(100_000L, 2000.0),
            success(110_000L, 2004.0)
        )
        workspace.observe(firstConnection, "XAUUSD", "1m").toList()
        val beforeReconnect = workspace.snapshot().formingCandle!!
        assertEquals(2000.0, beforeReconnect.open, 0.0)
        assertEquals(2004.0, beforeReconnect.high, 0.0)

        val secondConnection = repository(success(115_000L, 2001.0))
        val afterReconnect = workspace.observe(secondConnection, "XAUUSD", "1m").toList().last()

        assertEquals(MarketQuoteStreamStatus.UNAVAILABLE, afterReconnect.status)
        assertEquals(2000.0, afterReconnect.formingCandle!!.open, 0.0)
        assertEquals(2004.0, afterReconnect.formingCandle!!.high, 0.0)
        assertEquals(2001.0, afterReconnect.formingCandle!!.close, 0.0)
        assertTrue(afterReconnect.chartCandles.single().timestampMillis == 120_000L)
    }


    @Test
    fun silentFeedTimeoutRetainsLastFormingCandleButMarksWorkspaceError() = runBlocking {
        val workspace = StreamingMarketWorkspace(
            pipeline = StreamingCandlePipeline(
                MarketQuoteStreamMonitor(
                    nowMillis = { 300_000L },
                    maxAgeMillis = 300_000L,
                    idleTimeoutMillis = 25L
                )
            )
        )
        val silentRepository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) =
                kotlinx.coroutines.flow.flow<MarketDataResult<MarketQuote>> {
                    emit(
                        MarketDataResult.Success(
                            MarketQuote("XAUUSD", 1999.9, 2000.1, 2000.0, 100_000L, "test-provider")
                        )
                    )
                    kotlinx.coroutines.awaitCancellation()
                }
        }

        val snapshots = workspace.observe(silentRepository, "XAUUSD", "1m").toList()
        val latest = snapshots.last()

        assertEquals(MarketQuoteStreamStatus.ERROR, latest.status)
        assertEquals("Quote stream inactive for 25ms", latest.message)
        assertEquals(listOf(120_000L), latest.chartCandles.map { it.timestampMillis })
        assertTrue(latest.analysisCandles.isEmpty())
        assertFalse(latest.formingCandle!!.isClosed)
        assertEquals(2000.0, latest.formingCandle!!.close, 0.0)
    }

}

package com.aurism.app.data

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResilientMarketDataStreamRepositoryTest {

    @Test
    fun reconnectsWhenProviderStreamCompletesNormally() = runBlocking {
        val starts = AtomicInteger()
        val upstream = repository {
            flow {
                starts.incrementAndGet()
                emit(MarketDataResult.Unavailable("provider closed"))
            }
        }
        val resilient = resilient(upstream)
        val events = resilient.observeQuotes("XAUUSD").take(4).toList()

        assertEquals(2, starts.get())
        assertEquals(4, events.size)
        assertTrue(events.all { it is MarketDataResult.Unavailable })
        assertTrue(events.any {
            it is MarketDataResult.Unavailable && it.reason.contains("reconnecting")
        })
    }

    @Test
    fun reconnectsAfterAnIdleConnectionAndReportsTheTimeout() = runBlocking {
        val starts = AtomicInteger()
        val upstream = repository {
            flow<MarketDataResult<MarketQuote>> {
                starts.incrementAndGet()
                awaitCancellation()
            }
        }

        val events = resilient(upstream, idleTimeoutMillis = 20L)
            .observeQuotes("XAUUSD")
            .take(2)
            .toList()

        assertTrue(starts.get() >= 2)
        assertEquals(2, events.size)
        assertTrue(events.any {
            it is MarketDataResult.Unavailable && it.reason.contains("inactive for 20ms")
        })
    }

    @Test
    fun reportsTransportFailureAndReconnects() = runBlocking {
        val starts = AtomicInteger()
        val upstream = repository {
            flow<MarketDataResult<MarketQuote>> {
                starts.incrementAndGet()
                throw IOException("socket reset")
            }
        }

        val events = resilient(upstream)
            .observeQuotes("XAUUSD")
            .take(3)
            .toList()

        assertEquals(3, starts.get())
        assertEquals(3, events.size)
        assertTrue(events.all {
            it is MarketDataResult.Failure && it.message == "socket reset"
        })
    }

    @Test
    fun forwardsRealProviderQuotesUnchangedAcrossReconnects() = runBlocking {
        val quote = MarketQuote(
            "XAUUSD", 2000.0, 2000.5, 2000.25, 1_800_000_000_000L, "provider"
        )
        val upstream = repository {
            flow {
                emit(MarketDataResult.Success(quote))
                emit(MarketDataResult.Unavailable("temporary close"))
            }
        }

        val events = resilient(upstream).observeQuotes("XAUUSD").take(2).toList()

        assertEquals(MarketDataResult.Success(quote), events.first())
        assertEquals(MarketDataResult.Unavailable("temporary close"), events.last())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroIdleTimeout() {
        resilient(repository { flow { } }, idleTimeoutMillis = 0L)
    }

    private fun resilient(
        upstream: MarketDataStreamRepository,
        idleTimeoutMillis: Long = 100L
    ) = ResilientMarketDataStreamRepository(
        upstream = upstream,
        idleTimeoutMillis = idleTimeoutMillis,
        initialReconnectDelayMillis = 1L,
        maxReconnectDelayMillis = 4L
    )

    private fun repository(
        observe: (String) -> kotlinx.coroutines.flow.Flow<MarketDataResult<MarketQuote>>
    ) = object : MarketDataStreamRepository {
        override fun observeQuotes(symbol: String) = observe(symbol)
    }
}

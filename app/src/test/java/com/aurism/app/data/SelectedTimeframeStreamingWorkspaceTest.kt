package com.aurism.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SelectedTimeframeStreamingWorkspaceTest {
    @Test
    fun switchingTimeframeCancelsPreviousStreamAndCreatesFreshWorkspace() = runBlocking {
        val starts = AtomicInteger()
        val stops = AtomicInteger()
        val repository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = flow<MarketDataResult<MarketQuote>> {
                starts.incrementAndGet()
                try {
                    emit(MarketDataResult.Unavailable("test stream"))
                    awaitCancellation()
                } finally {
                    stops.incrementAndGet()
                }
            }
        }
        val selections = MutableStateFlow("1m")
        val workspaceCreations = AtomicInteger()
        val selector = SelectedTimeframeStreamingWorkspace(repository) {
            workspaceCreations.incrementAndGet()
            StreamingMarketWorkspace()
        }
        val received = mutableListOf<SelectedTimeframeStreamingSnapshot>()
        val job = launch { selector.observe("XAUUSD", selections).collect { received += it } }

        try {
            waitUntil { starts.get() == 1 && received.any { it.timeframe == "1m" } }
            selections.value = "5m"
            waitUntil { starts.get() == 2 && stops.get() == 1 && received.any { it.timeframe == "5m" } }

            assertEquals(2, workspaceCreations.get())
            assertTrue(received.all { it.timeframe == "1m" || it.timeframe == "5m" })
        } finally {
            job.cancel()
            job.join()
        }

        assertEquals(2, stops.get())
    }

    @Test
    fun duplicateTimeframeSelectionDoesNotRestartStream() = runBlocking {
        val starts = AtomicInteger()
        val repository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = flow<MarketDataResult<MarketQuote>> {
                starts.incrementAndGet()
                emit(MarketDataResult.Unavailable("test stream"))
                awaitCancellation()
            }
        }
        val selections = MutableStateFlow("15m")
        val job = launch {
            SelectedTimeframeStreamingWorkspace(repository)
                .observe("XAUUSD", selections)
                .collect {}
        }

        try {
            waitUntil { starts.get() == 1 }
            selections.value = " 15m "
            delay(50)
            assertEquals(1, starts.get())
        } finally {
            job.cancel()
            job.join()
        }
    }


    @Test
    fun acceptsThirtyMinuteTimeframe() = runBlocking {
        val starts = AtomicInteger()
        val repository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = flow<MarketDataResult<MarketQuote>> {
                starts.incrementAndGet()
                emit(MarketDataResult.Unavailable("test stream"))
            }
        }

        val received = SelectedTimeframeStreamingWorkspace(repository)
            .observe("XAUUSD", MutableStateFlow("30m"))
            .toList()

        assertEquals(1, starts.get())
        assertTrue(received.isNotEmpty())
        assertTrue(received.all { it.timeframe == "30m" })
    }

    @Test
    fun rejectsFourHourTimeframeBeforeOpeningProviderStream() = runBlocking {
        val starts = AtomicInteger()
        val repository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = flow<MarketDataResult<MarketQuote>> {
                starts.incrementAndGet()
                awaitCancellation()
            }
        }

        try {
            SelectedTimeframeStreamingWorkspace(repository)
                .observe("XAUUSD", MutableStateFlow("4h"))
                .collect {}
            throw AssertionError("4H must be rejected for the XAUS preview selector")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("Unsupported timeframe"))
        }

        assertEquals(0, starts.get())
    }

    @Test
    fun rejectsUnsupportedTimeframeBeforeOpeningProviderStream() = runBlocking {
        val starts = AtomicInteger()
        val repository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = flow<MarketDataResult<MarketQuote>> {
                starts.incrementAndGet()
                awaitCancellation()
            }
        }

        try {
            SelectedTimeframeStreamingWorkspace(repository)
                .observe("XAUUSD", MutableStateFlow("2h"))
                .collect {}
            throw AssertionError("Unsupported timeframe must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("Unsupported timeframe"))
        }

        assertEquals(0, starts.get())
    }

    @Test
    fun rejectsBlankSymbolBeforeObservingSelection() = runBlocking {
        val repository = object : MarketDataStreamRepository {
            override fun observeQuotes(symbol: String) = flow<MarketDataResult<MarketQuote>> {
                awaitCancellation()
            }
        }

        try {
            SelectedTimeframeStreamingWorkspace(repository)
                .observe("  ", MutableStateFlow("1m"))
                .collect {}
            throw AssertionError("Blank symbol must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertEquals("Symbol is required", expected.message)
        }
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            delay(10)
        }
        throw AssertionError("Condition was not reached in time")
    }
}

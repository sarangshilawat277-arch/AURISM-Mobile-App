package com.aurism.app.data

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketDataStreamRepositoryTest {

    @Test
    fun forwardsProviderUpdatesInOrderWithoutChangingTheirValues() = runBlocking {
        val first = MarketQuote("XAUUSD", 2000.0, 2000.5, 2000.25, 1_700_000_000_000L, "test-provider")
        val second = MarketQuote("XAUUSD", 2001.0, 2001.5, 2001.25, 1_700_000_001_000L, "test-provider")
        val repository = TestStreamRepository(
            listOf(
                MarketDataResult.Success(first),
                MarketDataResult.Success(second)
            )
        )

        val emissions = repository.observeQuotes("XAUUSD").toList()

        assertEquals(listOf(MarketDataResult.Success(first), MarketDataResult.Success(second)), emissions)
        assertEquals("XAUUSD", repository.requestedSymbol)
    }

    @Test
    fun preservesUnavailableAndFailureEventsInsteadOfInventingQuotes() = runBlocking {
        val unavailable = MarketDataResult.Unavailable("Provider disconnected")
        val failure = MarketDataResult.Failure("Provider stream error")
        val repository = TestStreamRepository(listOf(unavailable, failure))

        val emissions = repository.observeQuotes("XAUUSD").toList()

        assertEquals(listOf(unavailable, failure), emissions)
        assertTrue(emissions.none { it is MarketDataResult.Success })
    }

    private class TestStreamRepository(
        private val events: List<MarketDataResult<MarketQuote>>
    ) : MarketDataStreamRepository {
        var requestedSymbol: String? = null
            private set

        override fun observeQuotes(symbol: String) =
            events.asFlow().also { requestedSymbol = symbol }
    }
}

package com.aurism.app.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.util.Locale

/**
 * Lifecycle-safe selector for the currently visible streaming timeframe.
 *
 * Switching timeframe cancels the previous collection before starting a new
 * workspace. Each selection receives a fresh stateful workspace, preventing
 * candle history from one timeframe leaking into another. The caller owns the
 * collection scope (normally tied to the visible screen lifecycle).
 */
data class SelectedTimeframeStreamingSnapshot(
    val timeframe: String,
    val workspace: StreamingChartWorkspaceSnapshot
)

class SelectedTimeframeStreamingWorkspace(
    private val repository: MarketDataStreamRepository,
    private val workspaceFactory: () -> StreamingMarketWorkspace = { StreamingMarketWorkspace() }
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(
        symbol: String,
        selectedTimeframes: Flow<String>
    ): Flow<SelectedTimeframeStreamingSnapshot> {
        require(symbol.isNotBlank()) { "Symbol is required" }
        return selectedTimeframes
            .map { it.trim() }
            .distinctUntilChanged()
            .flatMapLatest { timeframe ->
                require(timeframe.isNotBlank()) { "Timeframe is required" }
                require(timeframe.uppercase(Locale.ROOT) in SUPPORTED_TIMEFRAMES) {
                    "Unsupported timeframe: $timeframe"
                }
                workspaceFactory()
                    .observe(repository, symbol, timeframe)
                    .map { snapshot ->
                        SelectedTimeframeStreamingSnapshot(timeframe, snapshot)
                    }
            }
    }
    private companion object {
        val SUPPORTED_TIMEFRAMES = setOf("1M", "5M", "15M", "30M", "1H", "1D")
    }
}

package com.aurism.app.data

/**
 * Loads independent chart/analysis workspaces for a set of timeframes.
 *
 * Results are kept separate so a slow or unavailable timeframe cannot be
 * mistaken for another timeframe's analysis. Loads are sequential in this
 * first version; provider-level batching can replace this without changing
 * the returned state contract.
 */
data class MultiTimeframeWorkspaceState(
    val symbol: String,
    val workspaces: Map<String, MarketWorkspaceState>
) {
    fun workspaceFor(timeframe: String): MarketWorkspaceState? = workspaces[timeframe]

    /** Merges one completed request into the latest state without replacing other timeframes. */
    fun withWorkspace(timeframe: String, workspace: MarketWorkspaceState): MultiTimeframeWorkspaceState {
        require(timeframe.isNotBlank()) { "Timeframe is required" }
        require(workspace.symbol.equals(symbol, ignoreCase = true)) {
            "Workspace symbol must match the multi-timeframe state"
        }
        require(workspace.timeframe.equals(timeframe, ignoreCase = true)) {
            "Workspace timeframe must match the requested timeframe"
        }
        return copy(workspaces = workspaces + (timeframe to workspace))
    }
}

class MultiTimeframeWorkspaceLoader(
    private val workspaceLoader: MarketWorkspaceLoader
) {
    /**
     * Refreshes one timeframe while retaining previously loaded timeframes.
     * A symbol change starts a fresh workspace to prevent cross-instrument data mixing.
     */
    suspend fun refreshOne(
        symbol: String,
        timeframe: String,
        previous: MultiTimeframeWorkspaceState? = null
    ): MultiTimeframeWorkspaceState {
        require(symbol.isNotBlank()) { "Symbol is required" }
        require(timeframe.isNotBlank()) { "Timeframe is required" }
        val workspaces = if (previous?.symbol == symbol) {
            previous.workspaces.toMutableMap()
        } else {
            linkedMapOf()
        }
        workspaces[timeframe] = workspaceLoader.refresh(symbol, timeframe)
        return MultiTimeframeWorkspaceState(symbol = symbol, workspaces = workspaces)
    }

    suspend fun refreshAll(
        symbol: String,
        timeframes: List<String>
    ): MultiTimeframeWorkspaceState {
        require(symbol.isNotBlank()) { "Symbol is required" }
        require(timeframes.isNotEmpty()) { "At least one timeframe is required" }
        require(timeframes.all { it.isNotBlank() }) { "Timeframes cannot be blank" }
        require(timeframes.distinct().size == timeframes.size) { "Timeframes must be unique" }

        val results = linkedMapOf<String, MarketWorkspaceState>()
        timeframes.forEach { timeframe ->
            results[timeframe] = workspaceLoader.refresh(symbol, timeframe)
        }
        return MultiTimeframeWorkspaceState(symbol = symbol, workspaces = results)
    }
}

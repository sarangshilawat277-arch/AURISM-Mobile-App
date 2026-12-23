package com.aurism.app

import com.aurism.app.data.Candle
import com.aurism.app.data.MarketDataResult

/**
 * Domain contracts for the ICT analysis workspace.
 *
 * These are descriptions of evidence from a real candle series, not trade
 * instructions. An implementation must not create events when source data is
 * missing or incomplete.
 */
enum class MarketDirection {
    BULLISH,
    BEARISH,
    NEUTRAL
}

enum class StructureEventType {
    BOS,
    CHOCH,
    MSS
}

data class PriceZone(
    val lowerPrice: Double,
    val upperPrice: Double
) {
    init {
        require(lowerPrice.isFinite() && upperPrice.isFinite()) {
            "Zone prices must be finite"
        }
        require(lowerPrice <= upperPrice) {
            "Zone lowerPrice must not exceed upperPrice"
        }
    }
}

data class StructureEvent(
    val type: StructureEventType,
    val direction: MarketDirection,
    val timeframe: String,
    val referencePrice: Double,
    val candleCloseTimeEpochMillis: Long,
    val closeConfirmed: Boolean,
    val displacementConfirmed: Boolean,
    val explanation: String
) {
    init {
        require(referencePrice.isFinite()) { "Reference price must be finite" }
        require(timeframe.isNotBlank()) { "Timeframe is required" }
        require(explanation.isNotBlank()) { "An evidence explanation is required" }
    }

    /** The project's initial BOS evidence rule: close beyond the level + displacement. */
    val meetsBosEvidenceRule: Boolean
        get() = type != StructureEventType.BOS ||
            (closeConfirmed && displacementConfirmed)
}

enum class LiquidityType {
    PREVIOUS_HIGH,
    PREVIOUS_LOW,
    EQUAL_HIGHS,
    EQUAL_LOWS
}

data class LiquidityReference(
    val type: LiquidityType,
    val zone: PriceZone,
    val timeframe: String,
    val sourceDescription: String
)

enum class AnalysisAvailability {
    READY,
    INSUFFICIENT_DATA,
    STALE_DATA,
    SOURCE_UNAVAILABLE
}

data class IctAnalysisSnapshot(
    val symbol: String,
    val timeframe: String,
    val availability: AnalysisAvailability,
    val structureEvents: List<StructureEvent>,
    val liquidityReferences: List<LiquidityReference>,
    val evaluatedAtEpochMillis: Long,
    val notes: List<String> = emptyList()
) {
    init {
        require(symbol.isNotBlank()) { "Symbol is required" }
        require(timeframe.isNotBlank()) { "Timeframe is required" }
    }
}

/**
 * Implementations will analyse verified market candles only.
 * No default or sample implementation is provided.
 */
interface IctAnalysisEngine {
    suspend fun analyse(
        symbol: String,
        timeframe: String,
        candles: List<Candle>
    ): MarketDataResult<IctAnalysisSnapshot>
}

/** True only when a complete ICT snapshot belongs to the chart's active timeframe. */
fun canRenderIctOverlays(snapshot: IctAnalysisSnapshot?, chartTimeframe: String): Boolean =
    snapshot != null &&
        snapshot.availability == AnalysisAvailability.READY &&
        chartTimeframe.isNotBlank() &&
        snapshot.timeframe == chartTimeframe

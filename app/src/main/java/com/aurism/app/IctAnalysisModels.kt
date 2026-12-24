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

/** Timeframe identifiers are normalized because providers may vary casing and surrounding whitespace. */
fun matchesTimeframe(left: String, right: String): Boolean =
    left.isNotBlank() && right.isNotBlank() &&
        left.trim().equals(right.trim(), ignoreCase = true)

/** True only when a complete ICT snapshot belongs to the chart's active timeframe. */
fun canRenderIctOverlays(snapshot: IctAnalysisSnapshot?, chartTimeframe: String): Boolean =
    snapshot != null &&
        snapshot.availability == AnalysisAvailability.READY &&
        matchesTimeframe(snapshot.timeframe, chartTimeframe)

/**
 * Returns a reason when an engine snapshot is unsafe to attach to a workspace.
 * Snapshot metadata and every overlay item must belong to the requested,
 * evaluated dataset; malformed engine output fails closed.
 */
fun analysisSnapshotValidationError(
    snapshot: IctAnalysisSnapshot,
    requestedSymbol: String,
    requestedTimeframe: String,
    verifiedCandles: List<Candle>,
    nowEpochMillis: Long,
    allowedFutureSkewMillis: Long = 5_000L
): String? {
    if (requestedSymbol.isBlank() || requestedTimeframe.isBlank()) return "Requested instrument or timeframe is blank"
    if (!snapshot.symbol.equals(requestedSymbol, ignoreCase = true) ||
        !matchesTimeframe(snapshot.timeframe, requestedTimeframe)
    ) return "Snapshot symbol/timeframe mismatch"
    if (verifiedCandles.isEmpty()) return "Verified candle history is empty"
    if (!verifiedCandles.last().isClosed) return "Latest verified candle is still forming"
    if (allowedFutureSkewMillis < 0L) return "Allowed future skew cannot be negative"
    if (snapshot.evaluatedAtEpochMillis <= 0L || nowEpochMillis <= 0L) return "Snapshot evaluation timestamp is invalid"
    if (snapshot.evaluatedAtEpochMillis > nowEpochMillis &&
        snapshot.evaluatedAtEpochMillis - nowEpochMillis > allowedFutureSkewMillis
    ) return "Snapshot evaluation timestamp is in the future"
    if (snapshot.availability != AnalysisAvailability.READY &&
        (snapshot.structureEvents.isNotEmpty() || snapshot.liquidityReferences.isNotEmpty())
    ) return "Non-ready snapshot contains overlay evidence"
    if (snapshot.structureEvents.any { event ->
            !matchesTimeframe(event.timeframe, requestedTimeframe) ||
                event.candleCloseTimeEpochMillis != verifiedCandles.last().timestampMillis ||
                event.candleCloseTimeEpochMillis > snapshot.evaluatedAtEpochMillis ||
                !event.referencePrice.isFinite() ||
                event.referencePrice <= 0.0 ||
                (event.direction == MarketDirection.BULLISH &&
                    (verifiedCandles.last().close <= event.referencePrice ||
                        verifiedCandles.last().close <= verifiedCandles.last().open)) ||
                (event.direction == MarketDirection.BEARISH &&
                    (verifiedCandles.last().close >= event.referencePrice ||
                        verifiedCandles.last().close >= verifiedCandles.last().open)) ||
                !event.closeConfirmed ||
                (event.type == StructureEventType.BOS && !event.meetsBosEvidenceRule) ||
                (event.type == StructureEventType.CHOCH && event.displacementConfirmed) ||
                (event.type == StructureEventType.MSS && !event.displacementConfirmed) ||
                (event.direction != MarketDirection.BULLISH && event.direction != MarketDirection.BEARISH)
        }
    ) return "Snapshot contains invalid or mismatched structure evidence"
    if (snapshot.liquidityReferences.any { reference ->
            !matchesTimeframe(reference.timeframe, requestedTimeframe) ||
                reference.zone.lowerPrice <= 0.0 ||
                reference.zone.upperPrice <= 0.0 ||
                reference.sourceDescription.isBlank()
        }
    ) return "Snapshot contains invalid or mismatched liquidity evidence"
    return null
}

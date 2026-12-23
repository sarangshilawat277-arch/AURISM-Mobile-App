package com.aurism.app

import com.aurism.app.data.Candle
import com.aurism.app.data.MarketDataResult
import kotlin.math.abs

/**
 * Conservative first-pass structure engine.
 *
 * It reports a BOS only when the latest candle closes beyond a confirmed
 * two-sided swing and its body is large relative to recent candle bodies.
 * It intentionally does not guess CHOCH/MSS or create trade instructions.
 */
class BasicIctAnalysisEngine(
    private val nowMillis: () -> Long,
    private val minimumCandles: Int = 30,
    private val maximumDataAgeMillis: Long = 120_000L,
    private val displacementMultiple: Double = 1.5
) : IctAnalysisEngine {

    init {
        require(minimumCandles >= 7)
        require(maximumDataAgeMillis > 0L)
        require(displacementMultiple > 0.0 && displacementMultiple.isFinite())
    }

    override suspend fun analyse(
        symbol: String,
        timeframe: String,
        candles: List<Candle>
    ): MarketDataResult<IctAnalysisSnapshot> {
        val evaluatedAt = nowMillis()
        val readiness = IctAnalysisPreconditions.evaluate(
            symbol = symbol,
            timeframe = timeframe,
            candles = candles,
            nowEpochMillis = evaluatedAt,
            maximumDataAgeMillis = maximumDataAgeMillis,
            minimumCandles = minimumCandles
        )

        if (!readiness.canAnalyse) {
            return MarketDataResult.Success(
                IctAnalysisSnapshot(
                    symbol = symbol.ifBlank { "UNKNOWN" },
                    timeframe = timeframe.ifBlank { "UNKNOWN" },
                    availability = readiness.availability,
                    structureEvents = emptyList(),
                    liquidityReferences = emptyList(),
                    evaluatedAtEpochMillis = evaluatedAt,
                    notes = readiness.notes
                )
            )
        }

        val latest = candles.last()
        val prior = candles.dropLast(1)
        val swingHigh = findLatestSwing(prior, isHigh = true)
        val swingLow = findLatestSwing(prior, isHigh = false)
        val averageBody = prior.takeLast(10).map { abs(it.close - it.open) }.average()
        val latestBody = abs(latest.close - latest.open)
        val displacementConfirmed = averageBody > 0.0 &&
            latestBody >= averageBody * displacementMultiple

        val event = when {
            swingHigh != null &&
                latest.close > swingHigh.high &&
                latest.close > latest.open &&
                displacementConfirmed -> StructureEvent(
                    type = StructureEventType.BOS,
                    direction = MarketDirection.BULLISH,
                    timeframe = timeframe,
                    referencePrice = swingHigh.high,
                    candleCloseTimeEpochMillis = latest.timestampMillis,
                    closeConfirmed = true,
                    displacementConfirmed = true,
                    explanation = "Latest candle closed above a confirmed swing high with qualifying bullish displacement."
                )

            swingLow != null &&
                latest.close < swingLow.low &&
                latest.close < latest.open &&
                displacementConfirmed -> StructureEvent(
                    type = StructureEventType.BOS,
                    direction = MarketDirection.BEARISH,
                    timeframe = timeframe,
                    referencePrice = swingLow.low,
                    candleCloseTimeEpochMillis = latest.timestampMillis,
                    closeConfirmed = true,
                    displacementConfirmed = true,
                    explanation = "Latest candle closed below a confirmed swing low with qualifying bearish displacement."
                )

            else -> null
        }

        val notes = buildList {
            add("Input data passed validation and freshness checks.")
            add("BOS requires both a close beyond a confirmed swing and displacement.")
            if (event == null) add("No qualifying BOS found on the latest candle.")
            add("CHOCH, MSS, and liquidity mapping are not implemented in this engine yet.")
            add("This is an educational structure observation, not a trade signal.")
        }

        return MarketDataResult.Success(
            IctAnalysisSnapshot(
                symbol = symbol,
                timeframe = timeframe,
                availability = AnalysisAvailability.READY,
                structureEvents = listOfNotNull(event),
                liquidityReferences = emptyList(),
                evaluatedAtEpochMillis = evaluatedAt,
                notes = notes
            )
        )
    }

    private fun findLatestSwing(candles: List<Candle>, isHigh: Boolean): Candle? {
        if (candles.size < 5) return null
        for (index in candles.lastIndex - 2 downTo 2) {
            val candidate = candles[index]
            val neighbours = candles.subList(index - 2, index) +
                candles.subList(index + 1, index + 3)
            val isSwing = if (isHigh) {
                neighbours.all { candidate.high > it.high }
            } else {
                neighbours.all { candidate.low < it.low }
            }
            if (isSwing) return candidate
        }
        return null
    }
}

package com.aurism.app

import com.aurism.app.data.Candle
import com.aurism.app.data.MarketDataResult
import kotlin.math.abs

/**
 * Conservative first-pass structure engine.
 *
 * It reports a BOS only when the latest candle closes beyond a confirmed
 * two-sided swing and its body is large relative to recent candle bodies.
 * Reversal labels are conservative: CHOCH is a close through opposing structure
 * without displacement; MSS requires that same break with displacement.
 */
class BasicIctAnalysisEngine(
    private val nowMillis: () -> Long,
    private val minimumCandles: Int = 30,
    private val maximumDataAgeMillis: Long? = null,
    private val displacementMultiple: Double = 1.5,
    private val equalLevelTolerancePrice: Double = 0.5
) : IctAnalysisEngine {

    init {
        require(minimumCandles >= 7)
        require(maximumDataAgeMillis == null || maximumDataAgeMillis > 0L)
        require(displacementMultiple > 0.0 && displacementMultiple.isFinite())
        require(equalLevelTolerancePrice >= 0.0 && equalLevelTolerancePrice.isFinite())
    }

    override suspend fun analyse(
        symbol: String,
        timeframe: String,
        candles: List<Candle>
    ): MarketDataResult<IctAnalysisSnapshot> {
        val evaluatedAt = nowMillis()
        val freshnessLimit = maximumDataAgeMillis ?: TimeframeFreshnessPolicy.maximumAgeMillis(timeframe) ?: 0L
        val readiness = IctAnalysisPreconditions.evaluate(
            symbol = symbol,
            timeframe = timeframe,
            candles = candles,
            nowEpochMillis = evaluatedAt,
            maximumDataAgeMillis = freshnessLimit,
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

        val priorBias = inferPriorBias(prior)
        val event = when {
            swingHigh != null &&
                latest.close > swingHigh.high &&
                latest.close > latest.open &&
                (displacementConfirmed || priorBias == MarketDirection.BEARISH) -> StructureEvent(
                    type = if (priorBias == MarketDirection.BEARISH && !displacementConfirmed)
                        StructureEventType.CHOCH
                    else if (priorBias == MarketDirection.BEARISH)
                        StructureEventType.MSS
                    else StructureEventType.BOS,
                    direction = MarketDirection.BULLISH,
                    timeframe = timeframe,
                    referencePrice = swingHigh.high,
                    candleCloseTimeEpochMillis = latest.timestampMillis,
                    closeConfirmed = true,
                    displacementConfirmed = displacementConfirmed,
                    explanation = when {
                        priorBias == MarketDirection.BEARISH && displacementConfirmed ->
                            "Latest candle closed above opposing confirmed structure with bullish displacement after a bearish sequence."
                        priorBias == MarketDirection.BEARISH ->
                            "Latest candle closed above opposing confirmed structure without qualifying displacement."
                        else -> "Latest candle closed above a confirmed swing high with qualifying bullish displacement."
                    }
                )

            swingLow != null &&
                latest.close < swingLow.low &&
                latest.close < latest.open &&
                (displacementConfirmed || priorBias == MarketDirection.BULLISH) -> StructureEvent(
                    type = if (priorBias == MarketDirection.BULLISH && !displacementConfirmed)
                        StructureEventType.CHOCH
                    else if (priorBias == MarketDirection.BULLISH)
                        StructureEventType.MSS
                    else StructureEventType.BOS,
                    direction = MarketDirection.BEARISH,
                    timeframe = timeframe,
                    referencePrice = swingLow.low,
                    candleCloseTimeEpochMillis = latest.timestampMillis,
                    closeConfirmed = true,
                    displacementConfirmed = displacementConfirmed,
                    explanation = when {
                        priorBias == MarketDirection.BULLISH && displacementConfirmed ->
                            "Latest candle closed below opposing confirmed structure with bearish displacement after a bullish sequence."
                        priorBias == MarketDirection.BULLISH ->
                            "Latest candle closed below opposing confirmed structure without qualifying displacement."
                        else -> "Latest candle closed below a confirmed swing low with qualifying bearish displacement."
                    }
                )

            else -> null
        }

        val liquidity = findLiquidityReferences(prior, timeframe)

        val notes = buildList {
            add("Input data passed validation and freshness checks.")
            add("BOS requires both a close beyond a confirmed swing and displacement.")
            add("CHOCH/MSS are labelled only when a two-swing directional sequence is established; MSS requires displacement.")
            if (event == null) add("No qualifying BOS, CHOCH or MSS found on the latest candle.")
            add("Liquidity references are candidate swing/equal-level observations, not guaranteed resting orders.")
            add("This is an educational structure observation, not a trade signal.")
        }

        return MarketDataResult.Success(
            IctAnalysisSnapshot(
                symbol = symbol,
                timeframe = timeframe,
                availability = AnalysisAvailability.READY,
                structureEvents = listOfNotNull(event),
                liquidityReferences = liquidity,
                evaluatedAtEpochMillis = evaluatedAt,
                notes = notes
            )
        )
    }


    /**
     * A directional sequence is accepted only when the two latest confirmed
     * swing highs and lows both progress in the same direction.
     */
    private fun inferPriorBias(candles: List<Candle>): MarketDirection {
        val highs = findSwingPoints(candles, true).takeLast(2)
        val lows = findSwingPoints(candles, false).takeLast(2)
        if (highs.size < 2 || lows.size < 2) return MarketDirection.NEUTRAL
        val higherHighs = highs[1].high > highs[0].high
        val higherLows = lows[1].low > lows[0].low
        val lowerHighs = highs[1].high < highs[0].high
        val lowerLows = lows[1].low < lows[0].low
        return when {
            higherHighs && higherLows -> MarketDirection.BULLISH
            lowerHighs && lowerLows -> MarketDirection.BEARISH
            else -> MarketDirection.NEUTRAL
        }
    }

    private fun findLiquidityReferences(candles: List<Candle>, timeframe: String): List<LiquidityReference> {
        val highs = findSwingPoints(candles, true)
        val lows = findSwingPoints(candles, false)
        val result = mutableListOf<LiquidityReference>()
        highs.lastOrNull()?.let {
            result += LiquidityReference(LiquidityType.PREVIOUS_HIGH, PriceZone(it.high, it.high),
                timeframe, "Most recent confirmed swing high")
        }
        lows.lastOrNull()?.let {
            result += LiquidityReference(LiquidityType.PREVIOUS_LOW, PriceZone(it.low, it.low),
                timeframe, "Most recent confirmed swing low")
        }
        addEqualLevels(highs.map { it.high }, LiquidityType.EQUAL_HIGHS, timeframe, result)
        addEqualLevels(lows.map { it.low }, LiquidityType.EQUAL_LOWS, timeframe, result)
        return result.distinctBy { Triple(it.type, it.zone.lowerPrice, it.zone.upperPrice) }
    }

    private fun addEqualLevels(
        prices: List<Double>,
        type: LiquidityType,
        timeframe: String,
        output: MutableList<LiquidityReference>
    ) {
        val sortedPrices = prices.sorted()
        var cluster = mutableListOf<Double>()

        fun emitCluster() {
            if (cluster.size >= 2) {
                output += LiquidityReference(
                    type,
                    PriceZone(cluster.first(), cluster.last()),
                    timeframe,
                    "${cluster.size} confirmed swing points grouped within configured price tolerance"
                )
            }
            cluster = mutableListOf()
        }

        sortedPrices.forEach { price ->
            if (cluster.isEmpty() || price - cluster.first() <= equalLevelTolerancePrice) {
                cluster += price
            } else {
                emitCluster()
                cluster += price
            }
        }
        emitCluster()
    }

    private fun findSwingPoints(candles: List<Candle>, isHigh: Boolean): List<Candle> {
        if (candles.size < 5) return emptyList()
        return (2..candles.lastIndex - 2).mapNotNull { index ->
            val candidate = candles[index]
            val neighbours = candles.subList(index - 2, index) +
                candles.subList(index + 1, index + 3)
            val swing = if (isHigh) neighbours.all { candidate.high > it.high }
                else neighbours.all { candidate.low < it.low }
            if (swing) candidate else null
        }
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

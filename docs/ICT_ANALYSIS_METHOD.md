# AURISM ICT analysis method

## Scope

AURISM's current engine is a conservative, rule-based educational heuristic. It is not a complete implementation of every ICT concept, does not predict price, and must not be interpreted as a trade instruction. Different ICT practitioners may define structure and displacement differently; the rules below describe exactly what this prototype currently checks.

## Input readiness

The engine requires, by default:

- At least 30 chronological candles.
- Valid, finite, positive OHLC values with internally consistent highs and lows.
- A supported timeframe and data within that timeframe's freshness window.
- A latest candle explicitly marked closed by the data source.

If these checks fail, the engine returns a non-ready status with no structure events. It does not infer a missing candle or treat a forming candle as closed.

## Confirmed swing points

A swing high is a candle whose high is strictly greater than the highs of the two candles immediately before it and the two immediately after it. A swing low is defined symmetrically using strictly lower lows.

The two candles to the right are required for confirmation. Consequently, the latest two candles cannot confirm a new swing point yet.

## Displacement heuristic

The engine calculates the arithmetic mean of the absolute candle-body sizes (abs(close - open)) across the ten candles immediately preceding the latest candle.

The latest candle qualifies as displacement when its body is at least 1.5 times the prior ten-candle average body (default configurable multiplier).

This is a simple relative-body-size filter. It does not measure volume, volatility regime, market impact, or the full ICT concept of displacement.

## BOS evidence

A bullish BOS candidate requires all of the following on the latest closed candle:

1. A confirmed swing high exists in the preceding candles.
2. The latest candle closes strictly above that swing high.
3. The latest candle is bullish (close > open).
4. The displacement heuristic qualifies.

A bearish BOS candidate applies the inverse conditions below a confirmed swing low. A wick crossing a level, a close exactly at the level, or a close without displacement is not a BOS under this rule.

## CHoCH and MSS heuristic

The engine first looks for a prior directional sequence using the two latest confirmed swing highs and lows:

- Bullish prior bias: both the later swing high and later swing low are higher.
- Bearish prior bias: both the later swing high and later swing low are lower.
- Otherwise: neutral / not established.

A close through the opposing confirmed swing, against an established prior bias, is labelled CHoCH when the displacement filter does not qualify and MSS when it does. These labels are deliberately limited to this simple two-swing context; ambiguous or neutral structure is not forced into a reversal label.

## Liquidity references

The engine may report the most recent confirmed swing high/low and clusters of swing highs/lows within the configured price tolerance (default 0.5 price units). These are candidate chart references only. They do not prove that resting orders exist at those prices.

## Known limitations and future validation

- Swing detection uses a fixed two-candle confirmation on each side.
- Displacement uses candle-body size only.
- Prior bias uses only the two latest confirmed highs and lows.
- The default equal-level tolerance is an absolute price amount and may need provider/instrument-aware calibration.
- Provider candle boundaries, session alignment, missing intervals, and symbol conventions must be validated before live integration.
- Tests cover deterministic rule boundaries, but historical replay and independent chart review are still required before any public release.

The engine must continue to present evidence and uncertainty, not buy/sell directions or guaranteed outcomes.
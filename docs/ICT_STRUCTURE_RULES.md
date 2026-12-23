# AURISM ICT Structure Rules (Initial Implementation)

This document describes the first conservative implementation. ICT terminology can vary between educators and traders, so these labels are explicit application rules rather than universal definitions.

## Input requirements
- Analyse only validated candles.
- The latest candle must be provider-confirmed closed.
- Candle timestamps are normalized to candle close time.
- The timeframe-specific freshness policy must pass.
- No event is emitted when the input is unavailable, incomplete, or stale.

## Swing points
- A swing high must be strictly higher than the two candles immediately before and after it.
- A swing low must be strictly lower than the two candles immediately before and after it.
- The two latest confirmed swing highs and lows are used to infer a prior directional sequence.
- Bullish sequence: both latest swing highs and latest swing lows are higher than their predecessors.
- Bearish sequence: both latest swing highs and latest swing lows are lower than their predecessors.
- Mixed or insufficient swing evidence is neutral.

## Structure events
- BOS: a closed candle body must close beyond a confirmed swing level and meet the configured displacement threshold. The default threshold compares the latest candle body with the average body of the previous ten candles.
- CHOCH: a closed candle closes through opposing confirmed structure against an established prior sequence, without meeting the displacement threshold.
- MSS: the same opposing structure break occurs and meets the displacement threshold.
- Reversal labels are emitted only when a prior bullish or bearish swing sequence is established. A neutral sequence is not guessed into a reversal.
- The initial engine evaluates the latest closed candle only; it does not yet build a complete historical event timeline.

## Important limitations
- Swing/fractal rules are a deliberately simple first pass and may not match every ICT interpretation.
- Displacement based on a recent average candle body is a configurable heuristic, not a universal ICT formula.
- Candidate swing/equal-high/equal-low references are price observations, not proof of resting orders or guaranteed liquidity.
- These outputs are educational chart observations, not trade recommendations, entries, exits, or risk instructions.
- This implementation has not yet been connected to a verified live XAUUSD data provider or the dashboard.

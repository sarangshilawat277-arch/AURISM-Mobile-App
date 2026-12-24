# Historical candle replay

## Purpose

AURISM's historical replay is an educational review mode. It advances through an existing, provider-supplied candle history so users can inspect how the rule-based ICT analysis changes as historical candles become visible. It does not predict future prices or place trades.

## Data rules

- Replay accepts a non-empty, strictly chronological sequence of provider-confirmed closed candles only.
- Forming candles are excluded.
- Every candle must have a non-negative close timestamp, finite positive OHLC prices, a valid high/low envelope, and either null volume or finite non-negative volume.
- Duplicate or out-of-order timestamps are rejected rather than silently sorted or repaired.
- Replay does not synthesize missing candles or fill gaps.

## Cursor behavior

- Replay starts at the first candle in the supplied history.
- The visible history contains only candles up to and including the current cursor.
- Previous/next operations are bounded at the first and last candle.
- Seeking selects the latest candle whose close timestamp is less than or equal to the requested timestamp; a request before the history returns no cursor.
- Exiting replay returns the chart to its normal workspace.
- Changing the selected timeframe exits replay to avoid mixing candle series.

## ICT analysis isolation

At each replay position, AURISM invokes the configured ICT analysis engine with only the replay-visible, closed candles. Later candles are never passed to the engine. The replay evaluation clock is set to the current candle's close timestamp so historical review does not use the wall-clock time as its analysis reference.

The engine may report insufficient history at early replay positions. That is expected and must remain visible rather than being replaced with a fabricated interpretation.

## Current integration limits

The replay core and Android navigation UI are implemented, but the dashboard currently uses the unavailable market-data adapter. Replay therefore remains unavailable until a permitted historical XAUUSD data provider is selected, connected and supplies validated candle history. The TradingView-style chart tab is still a placeholder.

Before public distribution, confirm provider terms for historical data display and redistribution, secure credentials outside the Android client, and complete device-level UI testing.

## Verification

Unit tests cover cursor boundaries, forward/backward stepping, seeking, rejection of forming/empty/duplicate/out-of-order histories, malformed OHLC and volume, invalid timestamps, and the guarantee that replay analysis receives only candles visible at the current cursor.

# AURISM — Android

AURISM is a mobile-first ICT day-trading analysis assistant prototype, beginning with XAUUSD (Gold).

## Current status

The repository contains a native Android application foundation and a Jetpack Compose dashboard.

- Android application (mobile-first; PC is outside the current release scope)
- Kotlin + Jetpack Compose
- Navy and electric-blue visual identity
- XAUUSD market workspace with a visible refresh control
- Timeframe selector: 1m, 5m, 15m, 1H, 4H, 1D
- Native AURISM chart workspace; the former TradingView placeholder is not presented as a working live chart
- Native OHLC candlestick renderer with visible candle count, price scale, time labels, horizontal navigation and pinch zoom
- Historical candle replay with bounded previous/next navigation and ICT recalculation using only closed candles visible at the replay cursor
- Replay input validation rejects malformed OHLC, non-finite prices, invalid timestamps and negative/non-finite volume
- ICT chart overlays are gated to a READY analysis snapshot matching the currently selected chart timeframe
- Multi-timeframe workspace coordinator retains independent state per timeframe and refreshes one selected timeframe without mixing candle sets
- Provider-neutral market quote and candle contracts with payload and freshness validation
- Market workspace loader coordinates quote retrieval, candle validation, feed-health status and ICT analysis
- Bounded retry wrapper retries transient provider failures with exponential backoff and preserves cancellation
- Explicit unavailable-provider adapter; no fabricated prices or candles are displayed
- ICT analysis contracts and first-pass BOS, CHoCH/MSS and candidate-liquidity analysis
- BOS evidence requires a confirmed close beyond structure plus displacement; opposing breaks against an established prior swing sequence are classified separately as CHoCH/MSS
- Readiness gates for minimum history, malformed candles, future timestamps, stale data and closed-candle status
- Approximate Tokyo, London and New York FX/metal session clock, including daylight-saving-aware timezone handling and next-session display
- Unit tests for market-data validation, workspace loading, multi-timeframe state, session-clock behavior and ICT analysis rules
- GitHub Actions workflow for unit tests and debug APK assembly
- Guest workspace access is available without labelling the app as a demo; no sample or synthetic market prices are shown
- No live XAUUSD data provider is connected yet
- TradingView Lightweight Charts Android wrapper is the selected open-source chart-library candidate; integration and attribution work remain pending
- No order placement or automated trade execution

## Build

Open this repository in Android Studio, allow Gradle sync, then run the app configuration on an Android device or emulator.

Requirements:
- Android Studio with Android SDK 35
- JDK 17
- AndroidX enabled in `gradle.properties`

The GitHub Actions workflow runs `:app:testDebugUnitTest` and then `:app:assembleDebug` on pushes and pull requests. Check the Actions tab for the current commit's result; a workflow run in progress is not a successful build.

## Architecture

- `data/MarketDataModels.kt` defines provider-neutral quote, candle, request and result contracts.
- `data/MarketDataValidator.kt` validates incoming provider payloads and quote freshness.
- `data/MarketWorkspaceLoader.kt` coordinates quote and candle requests, validation, feed-health status and analysis.
- `data/RetryingMarketDataRepository.kt` provides bounded retries for transient failures.
- `data/UnavailableMarketDataRepository.kt` is the current adapter. It deliberately reports that no provider is configured.
- `MultiTimeframeWorkspaceLoader.kt` manages independent timeframe workspaces.
- `MarketSessionClock.kt` calculates approximate global FX/metal session context using timezone-aware rules.
- `BasicIctAnalysisEngine.kt` contains initial rule-based structure and liquidity heuristics.
- `IctAnalysisPreconditions.kt` and `TimeframeFreshnessPolicy.kt` gate analysis when history is insufficient, malformed, stale, future-dated or still forming.
- `AurismCandleChart.kt` is the native Compose OHLC renderer. It does not generate sample data.
- `data/HistoricalCandleReplay.kt` provides deterministic, closed-candle-only replay and cursor-scoped ICT analysis; see [`docs/HISTORICAL_REPLAY.md`](docs/HISTORICAL_REPLAY.md).
- `IctAnalysisPanel.kt` presents analysis results or an explicit waiting state.

The BOS evidence rule requires a candle close beyond the reference structure level and a displacement confirmation. Breaks against an established opposing swing sequence are separately classified as CHoCH (without displacement) or MSS (with displacement). CHoCH/MSS classification and liquidity references are first-pass heuristics; they are not guaranteed interpretations of market structure. Equal-high/low and prior-high/low references are candidate chart levels, not evidence of actual resting orders.

The session clock shows approximate commonly referenced FX/metal session windows, not official exchange hours or trading signals. Local display time and daylight-saving changes are handled through timezone identifiers.

## ICT analysis method

The current rule-based structure heuristic, its exact BOS/CHoCH/MSS evidence requirements, swing confirmation, displacement threshold, liquidity-reference limitations, and known caveats are documented in [`docs/ICT_ANALYSIS_METHOD.md`](docs/ICT_ANALYSIS_METHOD.md). These are transparent prototype rules, not a complete or authoritative interpretation of every ICT concept.



TradingView access and chart integration constraints are documented in [`docs/TRADINGVIEW_INTEGRATION_DECISION.md`](docs/TRADINGVIEW_INTEGRATION_DECISION.md). Advanced Charts access is subject to TradingView's eligibility and licensing review; the native AURISM chart remains available regardless.

## Market data and chart integration

A live XAUUSD provider must be selected and configured before the app can display live prices or candles. Provider selection must account for XAUUSD coverage, historical OHLC availability across supported timeframes, update latency, API-key security, redistribution rights, attribution and commercial-use terms.

A chart library does not automatically include a market-data feed. TradingView chart integration requires an approved library or embed path and must comply with its applicable access and licensing terms. The current TradingView tab is a placeholder, not a live chart.

## Disclaimer

AURISM is an educational analysis and decision-support prototype. It does not provide guaranteed signals, financial advice, or trade execution.

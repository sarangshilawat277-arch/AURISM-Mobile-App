# AURISM — Android

AURISM is a mobile-first educational ICT chart-study app prototype, beginning with XAUUSD (Gold). It is for learning chart concepts only; it does not provide trade signals, broker connectivity, order placement or automated execution.

## Current status

The repository contains a native Android application foundation and a Jetpack Compose dashboard.

- Android application (mobile-first; PC is outside the current release scope)
- Kotlin + Jetpack Compose
- Navy and electric-blue visual identity
- XAUUSD market workspace with a visible refresh control
- Timeframe selector: 1m, 5m, 15m, 30m, 1H, 1D (XAUS preview intervals)
- Native AURISM chart workspace; the former TradingView placeholder is not presented as a working live chart
- Native OHLC candlestick renderer with visible candle count, price scale, time labels, horizontal navigation and pinch zoom
- Historical candle replay with bounded previous/next navigation and ICT recalculation using only closed candles visible at the replay cursor
- Replay input validation rejects malformed OHLC, non-finite prices, invalid timestamps and negative/non-finite volume
- ICT chart overlays are gated to a READY analysis snapshot matching the currently selected chart timeframe
- Multi-timeframe workspace coordinator retains independent state per timeframe and refreshes one selected timeframe without mixing candle sets
- Provider-neutral market quote and candle contracts with payload and freshness validation
- Market workspace loader coordinates quote retrieval, candle validation, feed-health status and ICT analysis
- Bounded retry wrapper retries transient provider failures with exponential backoff and preserves cancellation
- XAUS market-data adapter for an indicative spot reference quote and documented OHLC preview intervals; no fabricated prices or candles are displayed
- Thirty-second polling adapter with reconnect handling, explicit failure states, and unchanged-snapshot reachability heartbeats
- XAUS preview candles remain unverified (`isClosed=false`) because the provider documentation does not establish candle timestamp boundary semantics or a confirmed-close flag; they are excluded from ICT analysis and confirmed-history replay
- 4H provider-confirmed candles are unavailable from the current XAUS adapter; no synthetic OHLC is built from sampled spot observations
- ICT analysis contracts and first-pass BOS, CHoCH/MSS and candidate-liquidity analysis
- BOS evidence requires a confirmed close beyond structure plus displacement; opposing breaks against an established prior swing sequence are classified separately as CHoCH/MSS
- Readiness gates for minimum history, malformed candles, future timestamps, stale data and fully confirmed closed-candle history
- Approximate Tokyo, London and New York FX/metal session clock, including daylight-saving-aware timezone handling and next-session display
- Unit tests for market-data validation, workspace loading, multi-timeframe state, session-clock behavior and ICT analysis rules
- Firebase email/password and Google sign-in UI; both sign-in methods successfully passed a physical-device test on the Build #440 debug APK (2026-12-25). Password-reset delivery and release-signed authentication testing remain outstanding (see [Firebase setup](docs/FIREBASE_SETUP.md))
- GitHub Actions workflow for unit tests and debug APK assembly
- Guest workspace access is available without labelling the app as a demo; no sample or synthetic market prices are shown
- XAUS is connected as an indicative, read-only reference source; it is not a broker quote or executable price
- XAUS OHLC/quote-derived chart points are explicitly unverified visual previews for 1m, 5m, 15m, 30m, 1h and 1d; all remain excluded from ICT analysis and replay; 4H is unavailable
- TickFeed is a documentation-only candidate; no account, key, payment or connection has been created
- TradingView Lightweight Charts Android wrapper remains a chart-library candidate; the native Compose chart is the active chart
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
- `data/XausMarketDataRepository.kt` retrieves the indicative XAUS spot reference and documented OHLC preview data, validates freshness and payloads, and marks chart bars unconfirmed when provider close semantics are undocumented.
- `data/PollingMarketDataStreamRepository.kt` polls the permitted quote source every 30 seconds and forwards unchanged cached responses as reachability heartbeats.
- `data/StreamingCandlePipeline.kt` keeps feed health connected on identical heartbeat snapshots without creating duplicate candle updates.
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

XAUS currently supplies an indicative XAU/USD reference quote and unverified chart-preview data. The quote is not a broker quote or executable price. Preview bars are deliberately marked unconfirmed because the public documentation does not establish whether candle timestamps denote interval starts or closes, nor expose a confirmed-close flag. Consequently, these bars are not used for ICT calculations or confirmed-history replay. The 4H selector is omitted because XAUS does not document a verified 4H feed or candle semantics. See [`docs/MARKET_DATA_PROVIDER_REVIEW.md`](docs/MARKET_DATA_PROVIDER_REVIEW.md) for provider limitations and the adult-review gates for any future provider.

A chart library does not automatically include a market-data feed. TradingView chart integration requires an approved library or embed path and must comply with its applicable access and licensing terms. The current TradingView tab is a placeholder, not a live chart.

## Disclaimer

AURISM is an educational analysis and decision-support prototype. It does not provide guaranteed signals, financial advice, or trade execution.


## Release readiness

The current release gates, verified authentication evidence, market-data review requirements, and remaining adult-owner tasks are tracked in [`docs/RELEASE_READINESS.md`](docs/RELEASE_READINESS.md). A successful debug build is not a production release approval.

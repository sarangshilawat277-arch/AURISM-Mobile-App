# AURISM — Android

AURISM is a mobile-first ICT day-trading analysis assistant prototype, beginning with XAUUSD (Gold).

## Current status

The repository contains a native Android application foundation and a Jetpack Compose dashboard.

- Android application (mobile-first; PC is outside the current release scope)
- Kotlin + Jetpack Compose
- Navy and electric-blue visual identity
- XAUUSD market workspace with a visible refresh control
- Timeframe selector: 1m, 5m, 15m, 1H, 4H, 1D
- Two chart modes in the UI: native AURISM chart and a clearly marked TradingView integration placeholder
- Native OHLC candlestick renderer that draws only candles supplied by the data layer
- Provider-neutral market quote and candle contracts with payload validation
- Market workspace loader that coordinates quote retrieval, candle validation and ICT analysis
- Explicit unavailable-provider adapter; no fabricated prices or candles are displayed
- ICT analysis contracts and first-pass BOS, CHoCH/MSS and candidate-liquidity analysis
- BOS evidence requires both a confirmed candle close beyond structure and displacement
- Readiness gates for minimum history, malformed candles, future timestamps, stale data and closed-candle status
- Unit tests for market-data validation and ICT analysis rules
- GitHub Actions workflow for unit tests and debug APK assembly
- No live XAUUSD data provider is connected yet
- TradingView integration is not connected yet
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
- `data/MarketDataValidator.kt` validates incoming provider payloads.
- `data/MarketWorkspaceLoader.kt` coordinates quote and candle requests, validation, and analysis.
- `data/UnavailableMarketDataRepository.kt` is the current adapter. It deliberately reports that no provider is configured.
- `BasicIctAnalysisEngine.kt` contains initial rule-based structure and liquidity heuristics.
- `IctAnalysisPreconditions.kt` and `TimeframeFreshnessPolicy.kt` gate analysis when history is insufficient, malformed, stale, future-dated or still forming.
- `AurismCandleChart.kt` is the native Compose OHLC renderer. It does not generate sample data.
- `IctAnalysisPanel.kt` presents analysis results or an explicit waiting state.

The initial BOS evidence rule requires a candle close beyond the reference structure level and a displacement confirmation. CHoCH/MSS classification and liquidity references are first-pass heuristics; they are not guaranteed interpretations of market structure. Equal-high/low and prior-high/low references are candidate chart levels, not evidence of actual resting orders.

## Market data and chart integration

A live XAUUSD provider must be selected and configured before the app can display live prices or candles. Provider selection must account for XAUUSD coverage, historical OHLC availability across supported timeframes, update latency, API-key security, redistribution rights, attribution and commercial-use terms.

A chart library does not automatically include a market-data feed. TradingView chart integration requires an approved library or embed path and must comply with its applicable access and licensing terms. The current TradingView tab is a placeholder, not a live chart.

## Disclaimer

AURISM is an educational analysis and decision-support prototype. It does not provide guaranteed signals, financial advice, or trade execution.

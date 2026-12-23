# AURISM — Android

AURISM is a mobile-first ICT day-trading analysis assistant prototype, beginning with XAUUSD (Gold).

## Current status

The repository contains the Android project foundation and a native Jetpack Compose dashboard.

- Android application (mobile-first)
- Kotlin + Jetpack Compose
- Navy and electric-blue visual identity
- XAUUSD workspace placeholder
- Chart mode selector for the planned AURISM and TradingView-style experiences
- Timeframe selector: 1m, 5m, 15m, 1H, 4H, 1D
- ICT domain contracts for BOS, CHoCH, MSS, displacement evidence, and liquidity references
- Provider-neutral market quote and candle contracts with payload validation
- ICT input readiness gates for minimum history, malformed candles, future timestamps, and stale data
- Unit tests for market-data validation and ICT evidence/readiness rules
- GitHub Actions workflow for running unit tests and assembling a debug APK
- No live market feed connected yet
- No functioning chart renderer connected yet
- No order placement or automated trade execution

## Build

Open this repository in Android Studio, allow Gradle sync, then run the app configuration on an Android device or emulator.

Requirements:
- Android Studio with Android SDK 35
- JDK 17
- AndroidX enabled in `gradle.properties`

A GitHub Actions workflow runs `:app:testDebugUnitTest` and then attempts `:app:assembleDebug` on pushes and pull requests. Check the Actions tab for the current build result; a configured workflow is not proof that a build has passed.

## Architecture notes

Market data is represented by `data/MarketDataModels.kt` and validated by `data/MarketDataValidator.kt`. ICT analysis result contracts are represented by `IctAnalysisModels.kt`; `IctAnalysisPreconditions.kt` prevents analysis from proceeding with insufficient, malformed, future-dated, or stale candle history. These are contracts and input gates, not a live feed or a completed analysis engine.

The initial BOS evidence rule records whether a candle close and displacement have both been confirmed. Actual detection must be implemented and tested against verified candle data before the UI presents any event as detected.

## Data integration

A live XAUUSD market-data provider and any chart integration must be selected and configured with appropriate licensing and API permissions before displaying live prices. A chart library does not automatically include a market-data feed. Do not treat placeholder UI as live market data.

## Disclaimer

AURISM is an educational analysis and decision-support prototype. It does not provide guaranteed signals or execute trades.

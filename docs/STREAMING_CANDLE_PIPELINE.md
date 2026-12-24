# AURISM streaming candle pipeline

## Purpose

This document describes the provider-neutral streaming path. It is an integration contract, not evidence that a live provider is configured. The Android dashboard currently uses the unavailable repository, and the stream pipeline is not wired into the visible chart.

## Data path

1. A provider adapter implements `MarketDataStreamRepository.observeQuotes(symbol)`.
2. Each provider event is represented as `MarketDataResult.Success`, `Unavailable`, or `Failure`.
3. `RetryingMarketDataStreamRepository` may wrap the provider adapter. It retries only upstream transport exceptions, using bounded exponential backoff. It does not retry ordinary result events and propagates coroutine cancellation.
4. `MarketQuoteStreamMonitor` validates the instrument, quote fields, timestamp, and freshness. Invalid or stale quotes are emitted without exposing a usable quote.
5. `StreamingCandlePipeline` passes only connected, validated quotes to one `QuoteCandleAggregator` instance for the requested symbol and timeframe.
6. The aggregator emits completed-candle deltas and the current forming candle. It never fabricates candles for intervals with no quote.
7. `StreamingCandleHistory` accumulates those deltas into bounded chart snapshots. A single history instance must belong to one stream collector.

## Lifecycle and failure semantics

- A clean stream completion becomes an explicit unavailable state (`Quote stream ended`).
- An unexpected upstream exception becomes an error state after the retry wrapper exhausts its configured retry limit.
- Retry delays are bounded; cancellation is never retried or translated into a provider error.
- Ordinary provider `Unavailable` and `Failure` result events are surfaced as-is and are not automatically retried by the transport wrapper.
- Invalid and stale quote events do not become chart prices.
- If no event arrives within the monitor idle timeout (90 seconds by default), the monitor emits an explicit error state with no quote. This detects a silent feed stall; it does not itself restart the provider collection. A lifecycle owner or provider-specific reconnect policy must decide when to start a new collection.
- On disconnect, history retains the last verified candles for context, but the UI must show the feed as disconnected and must not imply that retained values are current.
- When reconnecting, the adapter must define whether it resumes from a sequence/cursor or starts a fresh stream. Duplicate and out-of-order quotes are rejected by the aggregator.
- If a reconnect resumes inside the same candle bucket, history preserves the prior open/high/low and updates the close. Volume is retained only when one side is missing; when both pre- and post-reconnect volume values exist, the merged volume is set to unknown because providers differ on whether volume is cumulative or incremental. A provider-specific volume contract is required before safely combining those values.
- A provider adapter must not silently replace missing data with synthetic values.

## Candle timestamp and boundary requirements

The current quote aggregator aligns bucket starts to UTC epoch boundaries and stores `Candle.timestampMillis` as the corresponding candle **close timestamp** (bucket start plus timeframe duration). This is a deliberate generic default, not a universal market convention. Before connecting a provider, confirm its XAUUSD session calendar and the exact boundary rules for 1m, 5m, 15m, 1H, 4H, and 1D candles. If the provider uses different boundaries, the adapter or aggregator must normalize them explicitly and tests must cover daylight-saving transitions and session gaps.

Provider-supplied historical candles must be normalized to the same close-time convention: `Candle.timestampMillis` is the candle close timestamp. Streaming aggregation uses this same convention, so ICT event timestamps remain consistent between historical and streamed data. The provider's explicit closed/forming indicator must be preserved. A latest forming candle must not be passed to closed-candle ICT analysis.

## UI integration gate

Before wiring this pipeline into the chart workspace:

- Select a provider with documented XAUUSD coverage.
- Verify the provider's current rights for the intended app distribution, including public display and redistribution.
- Confirm credentials can be protected appropriately; do not embed permanent secrets in the Android client.
- Implement provider-specific reconnect/backoff and lifecycle cancellation in the provider adapter. The generic retry wrapper is a reusable transport helper, not a substitute for provider-specific heartbeat, cursor-resume, or rate-limit behavior.
- Ensure the stream is started/stopped with the relevant screen or application lifecycle and is not duplicated by recomposition.
- Route accumulated history to the chart and closed candles to analysis separately.
- Keep a visible stale/disconnected indicator while retaining historical context.
- Add integration tests for reconnect, duplicate/out-of-order events, provider error, cancellation, and boundary alignment.

## Current implementation status

The monitor, quote-to-candle pipeline, bounded streaming history, and generic bounded transport retry wrapper are implemented with unit tests. No live provider adapter is selected or connected. The dashboard still uses `UnavailableMarketDataRepository`; therefore live charts are not available yet.

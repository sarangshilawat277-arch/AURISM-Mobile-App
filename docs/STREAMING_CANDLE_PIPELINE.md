# AURISM streaming candle pipeline

## Purpose

This document describes the provider-neutral streaming path. It is an integration contract, not evidence that a live provider is configured. The Android dashboard currently uses the unavailable repository, and the stream pipeline is not wired into the visible chart.

## Data path

1. A provider adapter implements `MarketDataStreamRepository.observeQuotes(symbol)`.
2. Each provider event is represented as `MarketDataResult.Success`, `Unavailable`, or `Failure`.
3. `MarketQuoteStreamMonitor` validates the instrument, quote fields, timestamp, and freshness. Invalid or stale quotes are emitted without exposing a usable quote.
4. `StreamingCandlePipeline` passes only connected, validated quotes to one `QuoteCandleAggregator` instance for the requested symbol and timeframe.
5. The aggregator emits completed-candle deltas and the current forming candle. It never fabricates candles for intervals with no quote.
6. `StreamingCandleHistory` accumulates those deltas into bounded chart snapshots. A single history instance must belong to one stream collector.

## Lifecycle and failure semantics

- A clean stream completion becomes an explicit unavailable state (`Quote stream ended`).
- An unexpected upstream exception becomes an error state.
- Coroutine cancellation is propagated; it must not be translated into a provider error.
- Invalid and stale quote events do not become chart prices.
- On disconnect, history retains the last verified candles for context, but the UI must show the feed as disconnected and must not imply that retained values are current.
- When reconnecting, the adapter must define whether it resumes from a sequence/cursor or starts a fresh stream. Duplicate and out-of-order quotes are rejected by the aggregator.
- A provider adapter must not silently replace missing data with synthetic values.

## Candle timestamp and boundary requirements

The current quote aggregator aligns buckets to UTC epoch boundaries. This is a deliberate generic default, not a universal market convention. Before connecting a provider, confirm its XAUUSD session calendar and the exact boundary rules for 1m, 5m, 15m, 1H, 4H, and 1D candles. If the provider uses different boundaries, the adapter or aggregator must normalize them explicitly and tests must cover daylight-saving transitions and session gaps.

Provider-supplied historical candles must be normalized so `Candle.timestampMillis` has the close-time meaning expected by `TimeframeFreshnessPolicy` and ICT readiness checks. The provider's explicit closed/forming indicator must be preserved. A latest forming candle must not be passed to closed-candle ICT analysis.

## UI integration gate

Before wiring this pipeline into the chart workspace:

- Select a provider with documented XAUUSD coverage.
- Verify the provider's current rights for the intended app distribution, including public display and redistribution.
- Confirm credentials can be protected appropriately; do not embed permanent secrets in the Android client.
- Implement reconnect/backoff and lifecycle cancellation in the provider adapter.
- Ensure the stream is started/stopped with the relevant screen or application lifecycle and is not duplicated by recomposition.
- Route accumulated history to the chart and closed candles to analysis separately.
- Keep a visible stale/disconnected indicator while retaining historical context.
- Add integration tests for reconnect, duplicate/out-of-order events, provider error, cancellation, and boundary alignment.

## Current implementation status

The monitor, quote-to-candle pipeline, and bounded streaming history are implemented as reusable components with unit tests. No live provider adapter is selected or connected. The dashboard still uses `UnavailableMarketDataRepository`; therefore live charts are not available yet.

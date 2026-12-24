# AURISM market-data provider requirements

AURISM must not display live XAUUSD prices until a provider is selected and its terms have been checked for the intended app distribution.

## Required capabilities

- Explicit XAUUSD instrument coverage (not an unrelated gold benchmark or delayed reference price).
- Clear quote timestamp and documented update frequency.
- Explicit candle-open/candle-close timestamp semantics and a reliable closed-candle indicator; forming candles must not be marked closed. `Candle.timestampMillis` must represent the candle close timestamp for both historical and streamed candles.
- OHLC candle history for 1m, 5m, 15m, 1H, 4H, and 1D.
- A documented streaming option or a clearly stated polling interval.
- Stable symbol mapping, timezone rules, and candle-boundary definitions.
- Published rate limits, uptime/support expectations, and error semantics.

## Permission and cost checks

Before integration, verify:
- Whether personal, educational, testing, and public app use are permitted.
- Whether displaying quotes/candles to app users counts as redistribution.
- Whether attribution is required.
- Whether commercial use requires a paid plan or separate agreement.
- Whether API credentials may be used in a mobile client or must be protected by a backend.
- Whether historical data and streaming data have separate permissions or limits.

A free developer key does not automatically grant redistribution rights.

## Integration acceptance checklist

A provider is eligible for implementation only after:
1. Its official documentation identifies the exact XAUUSD feed and data type.
2. Its current terms permit the intended display and distribution model.
3. Quote and candle payloads pass `MarketDataValidator`.
4. The provider explicitly confirms candle closure; AURISM rejects a still-forming latest candle for ICT structure analysis.
5. Stale, missing, malformed, and rate-limited responses are surfaced as unavailable rather than replaced with invented prices.
6. API credentials are not committed to the public repository or embedded as permanent client-side secrets.

## Chart-library separation

A chart renderer and a market-data provider are separate components. Selecting a chart library does not supply an XAUUSD feed or permission to redistribute one.

## Current status

No provider is selected or connected. The app must continue to show an explicit unavailable state until all checks above are satisfied.


## Current integration foundation

`MarketWorkspaceLoader` coordinates a refresh across the provider-neutral repository, quote/candle validation, and the ICT analysis engine. Quote status is independent from candle status, so a quote outage does not erase a valid chart series. Invalid candle payloads are blocked before they reach either chart rendering or analysis. This coordinator is ready for a permitted provider adapter; it does not create live data by itself.

## Stream inactivity handling

The provider-neutral `MarketQuoteStreamMonitor` waits for the next provider event with a configurable idle timeout (90 seconds by default). If no event arrives before the timeout, it emits an explicit error state without a quote. The timeout is a safety net, not a provider heartbeat guarantee: before production use, confirm the provider's expected heartbeat/update cadence and choose a timeout that is appropriate for that feed and market session. The generic monitor does not reconnect by itself. Provider-specific reconnect, heartbeat, sequence/cursor recovery, and rate-limit handling remain the adapter's responsibility.

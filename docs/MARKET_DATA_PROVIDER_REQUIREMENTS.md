# AURISM market-data provider requirements

AURISM adopts an XAUS-first, $0/month market-data scope: XAUS is the selected source for an attributed indicative XAU/USD reference quote and unverified visual chart previews. It is not approved as a confirmed-candle source for ICT analysis. The adult app owner must review the provider's current terms and attribution conditions before public distribution.

## Future confirmed-candle provider requirements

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

XAUS is selected as the no-key reference/preview source, not as a confirmed OHLC source. No provider is selected for confirmed OHLC history or ICT candle analysis. The XAUS adapter supplies an indicative reference quote and maps public chart-endpoint OHLC points into explicitly unverified preview candles (`isClosed=false`) for supported intervals. These previews may be rendered, but remain excluded from ICT analysis, historical replay, and confirmed 4H aggregation. Provider-confirmed candle history and ICT analysis must continue to show an unavailable/not-verified state until all checks above are satisfied.


## Current integration foundation

`MarketWorkspaceLoader` coordinates a refresh across the provider-neutral repository, quote/candle validation, and the ICT analysis engine. Quote status is independent from candle status, so a quote outage does not erase a valid chart series. Invalid candle payloads are blocked before they reach either chart rendering or analysis. This coordinator is ready for a permitted provider adapter; it does not create live data by itself.

## Stream inactivity handling

The provider-neutral `MarketQuoteStreamMonitor` waits for the next provider event with a configurable idle timeout (90 seconds by default). If no event arrives before the timeout, it emits an explicit error state without a quote. The timeout is a safety net, not a provider heartbeat guarantee: before production use, confirm the provider's expected heartbeat/update cadence and choose a timeout that is appropriate for that feed and market session. The generic monitor does not reconnect by itself. Provider-specific reconnect, heartbeat, sequence/cursor recovery, and rate-limit handling remain the adapter's responsibility.

## Free-tier provider screening (2026-12-24)

This is a preliminary documentation review, not legal approval. No provider below is currently authorized or configured in AURISM.

| Candidate | What public documentation says | AURISM decision |
|---|---|---|
| Twelve Data Basic | Free Basic is for personal/internal use and is not licensed to display data to outside app users. Business plans may permit customer-facing display, subject to exchange licensing; redistribution requires a separate agreement. Commercial use for regions outside the US requires additional approval. | Do not use the free Basic tier for an app-distributed feed. Revisit only if the provider confirms the intended India-based app display and required rights in writing. |
| iTick | Public commodity API material advertises XAU/USD quotes, streaming and OHLC history, but states that redistribution without permission is prohibited. | Not eligible for an app-facing feed without explicit written redistribution/display permission. |
| Goldprice.dev | Public free-plan material describes 15-minute-delayed spot prices and daily history only, with a visible attribution link for commercial use. | Does not meet AURISM's intraday 1m–4H candle requirement; not a full chart-feed solution. Verify the current provider terms before any use. |
| SiftingIO | Public commodity API material describes its free tier as evaluation/internal non-commercial use; customer-facing display is associated with eligible paid plans and licensing terms. | Free tier is not established as permission for public app display. Do not connect it on that basis. |

#### Additional official-source check (2026-12-24)

- Twelve Data's current commodities page says real-time and historical commodity market data is available on Grow and above; its individual Basic tier does not include commodity market data. Its individual pricing page says individual plans are for personal/internal use and app-user/public display requires a business plan. Its terms restrict external display/redistribution unless the tier, add-on, or written agreement expressly permits it. See https://twelvedata.com/commodities, https://twelvedata.com/pricing, and https://twelvedata.com/terms.
- MetalCharts public API documentation advertises a free allowance of 200 requests/month and a public-display attribution requirement, and a no-key live gold-price endpoint. The reviewed documentation does not establish intraday OHLC history/streaming for all six required intervals or a sufficiently clear XAUUSD instrument mapping. Treat it as a possible quote-only research lead, not an eligible chart-feed provider, until those capabilities are documented.

## Screening conclusion

No reviewed free tier is currently confirmed to satisfy both (a) the required XAUUSD intraday candle coverage and (b) permission to display the feed to AURISM app users. Therefore the provider-neutral confirmed-candle repository remains in its explicit unavailable state. XAUS supplies an indicative reference quote plus unverified OHLC preview points; neither is a substitute for provider-confirmed OHLC history. This is intentional and safer than embedding a free personal-use key or presenting delayed/daily-only prices as a live intraday feed.

A future provider can be added without changing the chart renderer: implement the existing `MarketDataRepository` contract, validate quotes/candles, and pass only validated data to the workspace. Keep provider credentials out of the Android client and public repository.

## XAUS candidate review (2026-12-24)

XAUS (xaus.com) is the strongest no-key candidate found so far for a read-only educational reference chart:

- Its published API states free commercial use for apps/sites, provided a visible source link to xaus.com is shown wherever data is displayed.
- `GET /api/v1/chart?symbol=xau&range=...&interval=...` returns OHLC points with Unix-second timestamps. Published intervals include 1m, 5m, 15m, 30m, 60m/1h, and 1d. Range limits vary by interval.
- `GET /api/v1/spot` provides an indicative XAU/USD spot reference about every 30 seconds while the market is open, with a quote timestamp and explicit fresh/stale/unavailable state.
- `GET /api/v1/intraday` is a sampled spot series recorded every five minutes, not exchange-grade OHLC candles.
- The provider explicitly describes prices as indicative mid-market reference rates, supplied as-is without warranty and not suitable for settlement, execution, or contractual valuation.

Official documentation: https://xaus.com/api/

### Integration gate before enabling candles

This is a promising candidate, not yet a connected or approved AURISM feed. Before writing the adapter:
1. Confirm the provider's timestamp convention for chart candles (interval open vs interval close) and whether the final returned candle is confirmed closed.
2. Confirm that its public-display attribution condition applies to AURISM's intended distribution and add a visible source link in the chart UI.
3. Preserve `data_state` exactly: fresh may be displayed as current reference data; stale and unavailable must be clearly labelled and must not be passed off as fresh.
4. The documented chart intervals do not include 4h. A 4h series would need carefully aligned aggregation from 1h candles, after the provider confirms candle boundaries and closure semantics.
5. Keep the chart label explicit: "Indicative XAU/USD reference data · XAUS", not broker-specific XAUUSD pricing or an execution quote.

Until these checks are implemented and tested, XAUS chart points may be shown only as unverified previews, and its quote only as a separately labelled indicative reference. The confirmed-candle chart provider remains unavailable. No sample values are to be substituted.


## XAUS adapter implementation status (2026-12-24)

The Android app now includes `XausMarketDataRepository` for the public
`GET https://xaus.com/api/v1/spot?compact=1` endpoint.

- The adapter accepts only XAUUSD and uses `spot_usd_oz` with the provider's
  `price_as_of` / `data_state.as_of` timestamp.
- It accepts only `data_state.status=fresh`, validates the response generation
  time, and lets the workspace freshness validator reject old/future quotes.
- The dashboard refreshes the reference quote about once per minute and shows
  the price per troy ounce, local quote time, and a clickable XAUS source link.
- HTTP errors, rate limiting, malformed payloads, stale/unavailable provider
  states, and timeouts do not produce replacement prices.
- XAUS prices are indicative mid-market references, not broker bid/ask quotes
  or executable prices.

**Important limitation:** the XAUS chart endpoint documents OHLC fields and
Unix-second timestamps but does not clearly specify whether each timestamp is
the candle open or close, nor does it provide a confirmed-close flag in the
published payload description. Therefore the current adapter maps those records only into AURISM preview candles with `isClosed=false`. The native chart may render them as unverified visual previews, but they are excluded from ICT analysis, replay, and confirmed 4H aggregation. Confirmed OHLC history and provider-backed ICT analysis remain unavailable until XAUS confirms timestamp boundaries and candle finality (or a separately permitted candle source is selected). The 4H aggregator is ready for correctly timestamped, provider-confirmed closed 1H candles, but it is not fed unverified chart data.

This is a real connected reference-price endpoint and an unverified chart-preview source, not a complete live confirmed-candlestick feed. Do not describe the chart preview or ICT candle analysis as confirmed/live.

## XAUS-first product scope (2026-12-25)

The current app is deliberately tailored to what XAUS documents rather than retaining a six-timeframe confirmed-candle promise:

- Primary data product: indicative XAU/USD mid-market reference quote, refreshed approximately every 30 seconds while available.
- Attribution: a visible, clickable XAUS source link must accompany displayed data. The adult app owner must re-check current provider terms before public distribution.
- Preview intervals exposed in the app: 1m, 5m, 15m, 30m, 1H and 1D. These are visual context only; every XAUS chart point remains unconfirmed (`isClosed=false`).
- 4H is not exposed as an available timeframe. Do not aggregate 4H from unconfirmed XAUS points or quote snapshots.
- ICT candle analysis and historical replay remain unavailable unless a separate source supplies provider-confirmed closed candles with documented timestamp boundaries.
- Quote snapshots may be displayed as indicative reference data, but must not be described as executable prices, broker quotes, or confirmed OHLC candles.
- No synthetic prices, interpolated OHLC, inferred candle closure, or fabricated volume may be introduced to make the chart appear complete.

This scope is the current zero-cost product target. The future confirmed-candle provider requirements above remain a separate, optional capability gate rather than a prerequisite for the XAUS reference/preview experience.

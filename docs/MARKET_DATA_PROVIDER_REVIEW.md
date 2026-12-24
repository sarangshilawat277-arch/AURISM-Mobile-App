# Market-data provider review — 24 December 2026

This note records public documentation findings for the AURISM educational, read-only XAUUSD workspace. It is an engineering review, not legal advice or approval to purchase a service.

## Current implementation: XAUS

- AURISM currently uses XAUS only for an indicative XAU/USD reference quote.
- XAUS documents free commercial use in apps and websites, no API key, a spot update cadence of about 30 seconds while the market is open, and a visible source link to xaus.com wherever displayed.
- XAUS describes its spot price as an indicative mid-market reference. It is not a broker quote or an executable price.
- AURISM now reads genuine OHLC points from the public chart endpoint for 1m, 5m, 15m, 30m, 1h and 1d preview timeframes. The native chart may display these points as an explicitly UNVERIFIED preview.
- XAUS documents t as Unix seconds but does not clearly establish candle timestamp open/close semantics or a provider-confirmed closed-candle flag. Every XAUS chart candle is therefore mapped with isClosed=false, labelled unverified, and excluded from ICT calculations, replay, and 4H aggregation.
- The 4H timeframe remains unavailable until the provider's candle boundary and close-confirmation rules can be established. Do not synthesize OHLC candles from XAUS five-minute sampled spot observations.

References:
- https://xaus.com/api/

## Candidate for a future candle adapter: TickFeed

Public documentation reviewed on 24 December 2026 describes:
- XAUUSD quote and OHLC candle endpoints.
- Candle intervals from M1 through H4 and D1.
- UTC candle timestamps labelled by interval start.
- A `complete` boolean that distinguishes confirmed candles from the currently forming candle.
- Gap reporting rather than silently filling missing intervals.
- Public terms allowing data and charts/results derived from it to be shown to users of an application, when that display is incidental to the application and is not a way to supply the data itself.

Important account and commercial constraints:
- TickFeed's published terms require account holders to be at least 18 years old. The student developer must not create or operate a TickFeed account.
- Its API is prepaid. The published price reviewed is USD 0.002 per quote and USD 0.002 per 100 returned candles, with top-ups starting at USD 5; a USD 29/month Developer plan is also listed. Prices and terms can change.
- A parent/guardian or authorised adult app owner would need to review the current terms, price, intended app display rights, and any applicable tax/payment details before considering this provider.
- AURISM must not embed a provider API key in the Android APK or commit it to source control. A future authenticated integration should keep credentials on an appropriately secured adult-managed backend and expose only authorised, read-only data to the app.
- This review does not establish that TickFeed has been selected, purchased, configured, or connected.

References:
- https://tickfeed.pro/for-developers
- https://tickfeed.pro/docs
- https://tickfeed.pro/plans
- https://tickfeed.pro/terms

## Integration gates before any provider switch

1. Adult app owner reviews the current provider contract, age/account requirements, cost, display licence, territories, audience, and intended distribution.
2. Confirm the exact XAUUSD instrument definition and whether the feed is indicative OTC spot data or another instrument.
3. Confirm UTC start-time candle semantics and map `complete=true` only to provider-confirmed closed candles.
4. Handle market closures, daily maintenance breaks, gaps, stale quotes, rate limits, pagination, timeouts, and provider outages explicitly.
5. Keep API credentials server-side; do not ask the student developer to paste credentials into chat or source code.
6. Run fixture-based parser tests and integration tests before enabling the provider in the app.
7. Continue to exclude forming candles from the chart's confirmed-history series and from ICT structure calculations.

## Current status

- XAUS indicative reference quote: implemented, attributed, and freshness checked.
- XAUS OHLC preview: wired to the native chart for documented intervals; all bars remain unconfirmed and are not eligible for ICT analysis.
- Verified XAUS OHLC candles: not enabled; 4H remains unavailable.
- TickFeed: documentation candidate only; no account, key, payment, or connection has been created.
- Native AURISM chart and ICT workspace: remain read-only and educational.
- No order entry, broker connection, or automated execution is in scope.

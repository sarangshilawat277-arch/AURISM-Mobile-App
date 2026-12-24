# AURISM release-readiness gates

This checklist separates implemented prototype capabilities from items that must be completed and verified before a public release. A checked item must have a reproducible test, documented approval, or review evidence; a UI placeholder is not completion evidence.

## Current prototype baseline

- [x] Android Compose dashboard and native OHLC candle renderer.
- [x] ICT structure analysis for confirmed closed candles, with explicit evidence rules.
- [x] Quote validation, freshness checks, streaming aggregation/history components, and unit tests.
- [x] Explicit unavailable-feed behavior; no synthetic prices or candles.
- [x] Authentication screen and provider-neutral repository contract.
- [x] CI unit-test and debug-APK build workflow.
- [ ] Live XAUUSD provider adapter connected to the dashboard.
- [ ] Production authentication provider connected.
- [ ] TradingView integration or licensed chart alternative connected.
- [ ] Signed release build and distribution review.

## Gate 1 — Market-data rights and reliability

- [ ] Publisher/guardian has reviewed and accepted the provider's current contract and pricing.
- [ ] Written rights cover the intended public app display, redistribution, territories, user count, and commercial use.
- [ ] XAUUSD instrument identity, quote fields, source timestamps, update cadence, and historical coverage are verified.
- [ ] Provider candle boundaries, timezone, session calendar, daylight-saving behavior, and closed/forming semantics are documented.
- [ ] Provider-specific heartbeat, reconnect, rate-limit, outage, and cursor-resume behavior are implemented.
- [ ] Provider credentials are held server-side or in an appropriately protected service; permanent secrets are not embedded in the APK or committed.
- [ ] Integration tests cover stale data, malformed data, duplicate/out-of-order events, reconnect, cancellation, and missing intervals.
- [ ] UI visibly distinguishes connected, stale, unavailable, invalid, and error states.
- [ ] No retained historical candle is presented as a current/live price after disconnect.

## Gate 2 — Chart and analysis correctness

- [ ] Chart source and data source are clearly identified to the user.
- [ ] TradingView use complies with the selected product's current embedding/library and attribution terms, if selected.
- [ ] All six supported timeframes are checked against provider candle boundaries.
- [ ] Forming candles are visually distinguished and excluded from closed-candle ICT calculations.
- [ ] BOS requires the documented body-close and displacement evidence; CHoCH/MSS includes prior-bias context.
- [ ] Equal highs/lows and previous highs/lows are labeled as candidate liquidity references, not confirmed resting orders.
- [ ] Tests include boundary cases, sparse history, gaps, and conflicting/ambiguous structure.
- [ ] The app does not describe heuristic analysis as certainty, a guaranteed signal, or a prediction.

## Gate 3 — Authentication, privacy, and security

- [ ] Production email/password and Google identity flows are configured in the app owner's provider project.
- [ ] Password reset, email verification, account deletion, and sign-out behavior are tested.
- [ ] Authentication tokens are stored using platform-appropriate secure storage and never logged.
- [ ] Privacy notice explains collected data, purpose, retention, deletion, processors, and contact route.
- [ ] Network traffic uses TLS; backend authorization and rate limits are tested.
- [ ] No private keys, service-account files, signing keystores, access tokens, or passwords are committed.
- [ ] Dependency and Android permission review is complete.

## Gate 4 — Product safety and user experience

- [ ] Educational-only purpose and no-order-execution boundary remain visible and accurate.
- [ ] No brokerage connection, order placement, or automated execution is enabled in this prototype release.
- [ ] Analysis panels explain evidence and uncertainty rather than issuing buy/sell instructions.
- [ ] Stale/disconnected data cannot be mistaken for a live feed.
- [ ] Accessibility labels, touch targets, text scaling, contrast, and screen-reader navigation are reviewed.
- [ ] Loading, empty, offline, error, and retry states are tested on physical Android devices.

## Gate 5 — Build and distribution

- [ ] CI passes on the exact release commit.
- [ ] Release APK/AAB is built reproducibly with the approved signing process.
- [ ] Signing material is controlled by the app owner and kept outside source control and chat.
- [ ] App identity, screenshots, store listing, support contact, privacy URL, and age/content declarations are reviewed.
- [ ] Supported Android versions and physical-device smoke tests are documented.
- [ ] Rollback, crash monitoring, and support procedures are ready.

## Release rule

Do not mark AURISM production-ready while any required gate remains unchecked. In particular, a successful debug build does not mean live charts, production authentication, commercial data rights, or a store-ready release are complete.

**Current live-chart status:** not available. The dashboard remains on the unavailable market-data repository until a permitted provider is selected, implemented, tested, and connected.

## Chart interaction regression coverage

The native chart interaction layer has additional automated unit coverage for viewport and gesture calculations:

- Zoom is normalized to a finite supported range before visible-candle calculations.
- Pan offsets are clamped to the available history and reset deliberately when the user changes the chart timeframe or requests a view reset.
- Drag accumulation is bounded to useful history, rejects non-finite or invalid gesture values, and is cleared when zoom changes so a remainder measured at the old candle width cannot create a jump.
- Candle hit-testing rejects invalid coordinates and plot geometry, handles plot-edge taps, and avoids integer overflow when calculating visible index bounds.
- Empty history and invalid plot widths do not produce chart movement or invalid candle selections.

These tests validate calculation boundaries; they do not replace visual, accessibility, performance, or physical-device testing. Those remain part of Gate 4 and the release smoke-test process.


# AURISM release-readiness gates

This checklist separates implemented prototype capabilities from items that must be completed and verified before a public release. A checked item must have a reproducible test, documented approval, or review evidence; a UI placeholder is not completion evidence.

## Current prototype baseline

- [x] Android Compose dashboard and native OHLC candle renderer.
- [x] ICT structure analysis for confirmed closed candles, with explicit evidence rules.
- [x] Quote validation, freshness checks, streaming aggregation/history components, and unit tests.
- [x] Explicit unavailable-feed behavior; no synthetic prices or candles.
- [x] Authentication screen and provider-neutral repository contract.
- [x] Firebase Authentication SDK/repository integration for email/password sign-in, account creation, sign-out, auth-state observation, and password-reset requests.
- [x] Google Services Gradle plugin declaration with conditional application when the app owner's private `app/google-services.json` is supplied; that file is excluded from source control.
- [x] CI unit-test and debug-APK build workflow.
- [x] CI unsigned release-variant compile validation passed in PR #27 workflow run #446; the unsigned artifact is for inspection only and is not a distributable release.
- [x] XAUS indicative XAU/USD reference quote wired to the dashboard with explicit attribution and connected/stale/unavailable states; it is not a confirmed OHLC candle feed.
- [x] Firebase project configured; Email/Password and Google sign-in both passed a physical-device test on Build #440 debug APK (2026-12-25). Production/release-signed authentication remains pending.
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

- [x] Firebase project is configured and Email/Password sign-in was successfully tested on a physical device using Build #440 (2026-12-25). Account creation and sign-out still require explicit regression testing.
- [ ] Password-reset email delivery/completion is end-to-end tested; email verification and account deletion are implemented and tested.
- [x] Android Credential Manager Google identity flow is implemented, configured, and Google sign-in succeeded on a physical device using Build #440 (2026-12-25). Repeat on the release-signed build.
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

**Release-build CI boundary:** The workflow now assembles and retains an unsigned release APK as a compile check. No keystore, signing password, upload key, Play publishing credential, or signed release artifact is created by CI. A successful unsigned build does not verify release-certificate Google sign-in, installability as a production release, or store readiness.

## Release rule

Do not mark AURISM production-ready while any required gate remains unchecked. In particular, a successful debug build does not mean live charts, production authentication, commercial data rights, or a store-ready release are complete.

**Current authentication status (updated 2026-12-25):** The private Firebase configuration is supplied to CI through the `GOOGLE_SERVICES_JSON` secret and is not committed. Firebase Email/Password and Google providers are enabled. Both sign-in methods successfully passed a physical-device test on the Build #440 debug APK. This does not prove production/release-signed authentication. Password-reset email delivery, account creation/sign-out regression, email verification, account deletion, App Check, privacy review, and production security validation remain open. A debug-device test is not a release approval.

**Current chart status:** AURISM adopts XAUS as its $0/month indicative XAU/USD reference and unverified visual-preview source, subject to the adult app owner reviewing current terms and visible attribution requirements before public distribution. The dashboard refreshes the indicative quote approximately every 30 seconds. Preview intervals are 1m, 5m, 15m, 30m, 1H and 1D; all preview points remain `isClosed=false` because XAUS does not establish candle timestamp boundaries or provider-confirmed close semantics. The 4H selector is omitted. Preview data is excluded from ICT analysis and historical replay. Confirmed OHLC history and provider-backed ICT candle analysis remain unavailable; quote/preview UI tests, current-terms review, and physical-device validation remain open.

## Verified CI evidence

- **Run #313:** completed successfully on 2026-12-24 for commit `084bc6a29578533ca01dcbdbed094477325f2274`.
- Unit tests, debug APK assembly, artifact upload, and workflow cleanup all passed.
- Artifact: `aurism-debug-apk`, 16,025,211 bytes; SHA-256 `187f68e5f57410dd956c315b3495aa6d792a8c75f047f58ff85a2a0b78cfdbc5`.
- [Run #313 workflow evidence](https://github.com/sarangshilawat277-arch/AURISM-Mobile-App/actions/runs/51541490006).
- The chart-control update enlarges the remaining small controls to 48dp and keeps the control row horizontally scrollable. This is source/CI evidence only; physical-device reachability and TalkBack review remain pending.
- This is a successful debug build, not a signed release and not evidence of physical-device testing or production readiness.

## Latest verified CI evidence

- **Run #378:** completed successfully on 2026-12-24 for commit `22672d5e2f7720c60467e5f18fe1124d9ec42b02`.
- Unit tests, debug APK assembly, artifact upload, and workflow cleanup all passed.
- Artifact: `aurism-debug-apk`, 18,465,840 bytes; SHA-256 `cffcce933954bd23df713cb2eeffc8a421aa7d9ce98e4d1438a5cdee5cef9dc9`.
- [Run #378 workflow evidence](https://github.com/sarangshilawat277-arch/AURISM-Mobile-App/actions/runs/51593116078).
- This is a successful debug build, not a signed release and not evidence of physical-device testing or production readiness.

## Previous verified CI evidence

- **Run #375:** completed successfully on 2026-12-24 for commit `c9a5e1b0acdae49d34a36d7d2ae2914afc719a85`.
- Unit tests, debug APK assembly, artifact upload, and workflow cleanup all passed.
- Artifact: `aurism-debug-apk`, 18,465,508 bytes; SHA-256 `cf200589ccdb71435830721539cad13692d69e1cb14815e0f0007603d4731ea3`.
- [Run #375 workflow evidence](https://github.com/sarangshilawat277-arch/AURISM-Mobile-App/actions/runs/51592472764).
- This is a successful debug build, not a signed release and not evidence of physical-device testing or production readiness.

## Chart interaction regression coverage

The native chart interaction layer has additional automated unit coverage for viewport and gesture calculations:

- Zoom is normalized to a finite supported range before visible-candle calculations.
- Pan offsets are clamped to the available history and reset deliberately when the user changes the chart timeframe or requests a view reset.
- Drag accumulation is bounded to useful history, rejects non-finite or invalid gesture values, and is cleared when zoom changes so a remainder measured at the old candle width cannot create a jump.
- Candle hit-testing rejects invalid coordinates and plot geometry, handles plot-edge taps, and avoids integer overflow when calculating visible index bounds.
- Empty history and invalid plot widths do not produce chart movement or invalid candle selections.

These tests validate calculation boundaries; they do not replace visual, accessibility, performance, or physical-device testing. Those remain part of Gate 4 and the release smoke-test process.

## Manual Android chart smoke-test plan

Run this plan on an emulator and at least one physical Android device before a release candidate. Record device model, Android version, app commit, tester, date, and pass/fail notes. Do not mark a check complete based only on source inspection.

| Scenario | Manual action | Expected result |
|---|---|---|
| Unavailable feed | Launch with no market provider configured | The workspace reports unavailable data; it does not invent a quote or candle. |
| Timeframe change | Select each supported timeframe in turn | The selected timeframe is visibly updated; the chart does not mix history from another timeframe. |
| Chart navigation | Drag horizontally, then use older/newer and jump-to-latest controls | History navigation remains bounded; controls do not crash or select outside the available history. |
| Zoom | Use plus/minus controls and pinch zoom, then drag | Zoom remains within supported bounds; changing zoom does not cause a sudden horizontal jump. |
| Reset | Pan and zoom, then activate reset | The viewport returns to its intended latest-history view. |
| Candle inspection | Tap candles near the plot edges and use previous/next inspection | The selected candle and OHLC details correspond to a visible candle; invalid plot space does not select one. |
| Historical replay | Start replay, move the cursor, step backward/forward, then exit | Only candles visible at the replay cursor feed replay analysis; exit restores the normal workspace. |
| Accessibility | Navigate controls with TalkBack and test enlarged system text | Controls have understandable labels and remain reachable without clipped or overlapping content. |
| Lifecycle | Rotate if supported, background and resume the app | The app remains usable and does not show retained history as a live quote after a disconnect. |

Capture screenshots or a short test record for failures and fix them before signing a release. This plan is pending execution; it is not evidence that device testing has passed.


## Latest repository verification (2026-12-25)

- PR #9 timestamp-freshness validation fix was merged; main-branch CI run #405 passed unit tests, debug APK assembly, artifact upload, and cleanup.
- PR #10 changed the connected feed health label from `LIVE` to `CONNECTED` to avoid implying tick-level or executable pricing for the 30-second indicative XAUS reference. Its Android CI run #406 passed unit tests, debug APK assembly, artifact upload, and cleanup before merge.
- These are debug-build checks only. They do not satisfy provider licensing, confirmed OHLC, production authentication, device testing, or signed-distribution gates.


## Latest verified CI evidence (2026-12-24; see current README/Firebase guide for later auth test)

- PR #11 documentation clarification merged to `main`; its PR workflow run #408 passed unit tests, debug APK assembly, artifact upload, and cleanup.
- Main-branch workflow run #409 passed unit tests, debug APK assembly, artifact upload, and cleanup on the post-merge main commit.
- [Main CI run #409](https://github.com/sarangshilawat277-arch/AURISM-Mobile-App/actions/runs/51616346399).
- These are debug-build checks only. They do not satisfy provider licensing, confirmed OHLC, production authentication, physical-device testing, or signed-distribution gates.


## Latest CI verification (2026-12-25; PR #27)

- PR #27 added unsigned release-variant compilation and short-lived artifact upload; it was merged to `main` at commit `e525f5336e42e09d41abd3e377dca1901f694912`.
- PR workflow run #446 passed all steps: Firebase configuration validation, unit tests, debug APK assembly, unsigned release APK assembly, fingerprint verification, both artifact uploads, and cleanup.
- [PR #27 workflow run #446](https://github.com/sarangshilawat277-arch/AURISM-Mobile-App/actions/runs/51763173180).
- Artifacts: `aurism-debug-apk` (19,336,121 bytes) and `aurism-unsigned-release-apk` (12,991,335 bytes); both expire after seven days. The unsigned APK is not install-ready or distributable.
- A post-merge `main` CI run was queued as run #447 for commit `e525f5336e42e09d41abd3e377dca1901f694912`; its result must be checked separately.
- This confirms compilation only. It does not satisfy release signing, release-certificate Google authentication, data-provider rights, confirmed OHLC chart integration, privacy/security review, or physical-device release smoke testing.

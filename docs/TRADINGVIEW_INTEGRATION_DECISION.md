# AURISM TradingView integration decision

## Decision

Keep the native AURISM candlestick chart as the supported chart and fallback. Treat TradingView Advanced Charts as a gated future integration, not as an immediately available dependency.

The earlier suggestion to start directly with the Advanced Chart embed needs a licensing clarification: TradingView's Advanced Charts library is not generally offered for personal, hobby, study, or testing projects. TradingView says access is for companies using it in public web projects or applications, and its application process requires a registered legal entity, a dedicated domain, and a working website. The app owner/publisher must review eligibility and terms before any library is added.

## What the TradingView products mean

- **Advanced Charts:** A self-hosted charting library. TradingView documents Android/iOS WebView integration, but the library must be connected to the app's own datafeed. It does not provide TradingView market data.
- **TradingView Widgets:** Hosted widgets with data supplied by TradingView. The current widget documentation describes website embedding. Do not assume that website embedding permission automatically covers distribution inside a native Android app; confirm the applicable terms for that use before shipping it.
- **Lightweight Charts:** An open-source charting library under Apache 2.0. It is a possible alternative for a TradingView-style visual renderer if Advanced Charts access is unavailable. It does not provide market data and would still need an authorized feed.

Trading Platform is not a target for AURISM: it is broker-oriented and includes trading functionality, which is outside AURISM's educational, no-order-execution scope.

## Android implementation constraints

TradingView documents that Advanced Charts can run inside an Android WebView and that a native-to-WebView bridge may be implemented when needed. If access is approved later, the integration should:
1. Be isolated behind a chart-provider interface so the native chart remains available.
2. Keep JavaScript bridge methods narrowly scoped; never expose credentials or privileged native operations.
3. Load only the approved, locally hosted library assets and approved origins.
4. Identify chart source and market-data source separately in the UI.
5. Preserve AURISM's six timeframes and ensure ICT analysis continues to use validated, closed OHLC candles from AURISM's own data pipeline.
6. Be tested for lifecycle, offline, WebView compatibility, touch gestures, accessibility, and fallback behavior.

## Market-data boundary

A chart renderer is not a market-data licence. Advanced Charts requires AURISM to supply its own datafeed. TradingView Widgets include TradingView-supplied data, but that does not automatically establish that the chosen symbol, delay, redistribution rights, or native-app distribution are suitable for this project.

AURISM must continue to show the explicit unavailable-feed state until the app owner has confirmed the provider's terms and an authorized XAUUSD source is implemented and tested. Never substitute sample or fabricated prices.

## Approval and next steps

- [ ] App owner/publisher confirms whether a registered legal entity, dedicated domain, and working website are available for an Advanced Charts application.
- [ ] App owner/publisher reviews current TradingView eligibility, licensing, attribution, and native-app distribution terms.
- [ ] If Advanced Charts access is approved, obtain the library through TradingView's authorized process and implement it in a WebView behind the chart-provider interface.
- [ ] If Advanced Charts is not available, evaluate Lightweight Charts under its Apache 2.0 licence or continue with the native AURISM chart.
- [ ] Separately select a permitted XAUUSD data provider and verify public display/redistribution rights before connecting data.
- [ ] Run CI and physical-device regression tests before marking the integration complete.

Provider contracts, licensing, account ownership, and publication decisions belong to the adult app owner/publisher. No credentials or private keys should be shared in chat or committed to the repository.

## Official references

- TradingView Advanced Charts mobile/WebView documentation: https://www.tradingview.com/charting-library-docs/latest/mobile_specifics/
- TradingView charting library eligibility and product FAQ: https://www.tradingview.com/free-charting-libraries/
- TradingView widget documentation: https://www.tradingview.com/widget-docs/getting-started/
- TradingView widget formats: https://www.tradingview.com/widget-docs/widget-formats/
- TradingView Lightweight Charts: https://www.tradingview.com/lightweight-charts/

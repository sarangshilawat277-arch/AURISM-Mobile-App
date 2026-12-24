# AURISM chart-engine decision

## Direction

Keep the existing native Jetpack Compose candlestick renderer as the current working chart surface. Remove the inactive TradingView placeholder from the user interface so AURISM does not advertise an unavailable chart mode.

Evaluate TradingView Lightweight Charts Android wrapper as the next open-source chart-engine integration. The official Android wrapper renders Lightweight Charts in an Android WebView and is published on Maven Central. Its upstream README currently documents the wrapper dependency and Android WebView requirements.

## License and attribution

The Lightweight Charts library and Android wrapper are Apache License 2.0 projects. The upstream project requires AURISM to identify TradingView as the chart-library creator, include the attribution notice from its NOTICE file, and provide a TradingView link in the app. This attribution requirement must be implemented if the library is integrated.

## Data boundary

The chart library is a renderer only. It does not supply XAUUSD quotes or candles and does not grant permission to redistribute market data. AURISM must continue to show an explicit unavailable state until a permitted provider is connected. No sample or fabricated market prices may be shown as live.

## Integration acceptance

- [ ] Add a pinned, verified Android wrapper version from Maven Central.
- [ ] Implement a Compose-hosted chart view with safe lifecycle handling and an error listener.
- [ ] Configure AURISM's navy/electric-blue presentation and candlestick styling.
- [ ] Convert only validated AURISM Candle records into chart series data.
- [ ] Keep forming candles distinct and exclude them from closed-candle ICT calculations.
- [ ] Preserve the six supported timeframe controls and chart-source/data-source labels.
- [ ] Add required upstream attribution notice and TradingView link.
- [ ] Verify build, tests, device rendering, touch interactions, rotation, and WebView failure states.

## Current status

The inactive TradingView placeholder has been removed from the dashboard. The existing native AURISM chart remains the active chart. The Lightweight Charts Android wrapper is selected for technical evaluation, not yet integrated. Live XAUUSD data remains unavailable until an independently permitted provider is selected and implemented.

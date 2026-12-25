package com.aurism.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import com.aurism.app.data.Candle
import com.aurism.app.data.HistoricalCandleReplay
import com.aurism.app.data.FeedConnectionStatus
import com.aurism.app.data.FourHourAggregatingMarketDataRepository
import com.aurism.app.data.MarketWorkspaceLoader
import com.aurism.app.data.MultiTimeframeWorkspaceLoader
import com.aurism.app.data.MultiTimeframeWorkspaceState
import com.aurism.app.data.RetryingMarketDataRepository
import com.aurism.app.data.XausMarketDataRepository
import com.aurism.app.data.PollingMarketDataStreamRepository
import com.aurism.app.data.StreamingMarketWorkspace
import com.aurism.app.data.MarketQuoteStreamStatus
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF081426)
private val Panel = Color(0xFF11233B)
private val ElectricBlue = Color(0xFF258BFF)
private val Muted = Color(0xFF9FB2C9)
private val White = Color(0xFFF4F8FF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { AURISMRoot() } }
    }
}

@Composable
fun AURISMDashboard(
    onExitWorkspace: () -> Unit = {},
    isAuthenticated: Boolean = false,
    authStatusMessage: String? = null,
    isSigningOut: Boolean = false
) {
    var selectedTimeframe by remember { mutableStateOf("15m") }
    var selectedCandleCount by remember { mutableIntStateOf(60) }
    var chartResetViewKey by remember { mutableIntStateOf(0) }
    var refreshMessage by remember { mutableStateOf("Data provider not connected") }
    var quoteHealth by remember { mutableStateOf(FeedConnectionStatus.UNAVAILABLE) }
    var latestQuote by remember { mutableStateOf<com.aurism.app.data.MarketQuote?>(null) }
    val uriHandler = LocalUriHandler.current
    var chartHealth by remember { mutableStateOf(FeedConnectionStatus.UNAVAILABLE) }
    var candles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var streamingPreviewCandles by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var analysisSnapshot by remember { mutableStateOf<IctAnalysisSnapshot?>(null) }
    var replay by remember { mutableStateOf<HistoricalCandleReplay?>(null) }
    var replayAnalysis by remember { mutableStateOf<IctAnalysisSnapshot?>(null) }
    val chartCandles = replay?.visibleCandles ?: streamingPreviewCandles.ifEmpty { candles }
    val chartAnalysis = if (replay != null) replayAnalysis else if (streamingPreviewCandles.isNotEmpty()) null else analysisSnapshot
    var refreshRequestId by remember { mutableStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var multiTimeframeState by remember { mutableStateOf(MultiTimeframeWorkspaceState("XAUUSD", emptyMap())) }
    var sessionSnapshot by remember {
        mutableStateOf(MarketSessionClock.snapshot(java.time.Instant.now(), java.time.ZoneId.systemDefault()))
    }
    LaunchedEffect(Unit) {
        while (true) {
            sessionSnapshot = MarketSessionClock.snapshot(java.time.Instant.now(), java.time.ZoneId.systemDefault())
            delay(60_000L)
        }
    }
    val scope = rememberCoroutineScope()
    val xausRepository = remember { XausMarketDataRepository() }
    val workspaceLoader = remember {
        MarketWorkspaceLoader(
            repository = RetryingMarketDataRepository(
                FourHourAggregatingMarketDataRepository(
                    com.aurism.app.data.CompositeMarketDataRepository(
                        quoteRepository = xausRepository,
                        candleRepository = xausRepository
                    )
                )
            ),
            analysisEngine = BasicIctAnalysisEngine(nowMillis = { System.currentTimeMillis() })
        )
    }
    val multiTimeframeLoader = remember { MultiTimeframeWorkspaceLoader(workspaceLoader) }
    val streamingWorkspace = remember { StreamingMarketWorkspace() }
    LaunchedEffect(selectedTimeframe, xausRepository) {
        streamingPreviewCandles = emptyList()
        streamingWorkspace.reset()
        streamingWorkspace.observe(
            repository = PollingMarketDataStreamRepository(xausRepository, 30_000L),
            symbol = "XAUUSD",
            timeframe = selectedTimeframe
        ).collect { snapshot ->
            streamingPreviewCandles = snapshot.chartCandles.map { it.copy(isClosed = false) }
            when (snapshot.status) {
                MarketQuoteStreamStatus.CONNECTED -> {
                    quoteHealth = FeedConnectionStatus.CONNECTED
                    chartHealth = FeedConnectionStatus.UNVERIFIED
                }
                MarketQuoteStreamStatus.STALE -> {
                    quoteHealth = FeedConnectionStatus.STALE
                    chartHealth = FeedConnectionStatus.UNVERIFIED
                }
                MarketQuoteStreamStatus.UNAVAILABLE -> {
                    quoteHealth = FeedConnectionStatus.UNAVAILABLE
                    chartHealth = if (streamingPreviewCandles.isEmpty()) FeedConnectionStatus.UNAVAILABLE else FeedConnectionStatus.UNVERIFIED
                }
                MarketQuoteStreamStatus.ERROR -> {
                    quoteHealth = FeedConnectionStatus.ERROR
                    chartHealth = if (streamingPreviewCandles.isEmpty()) FeedConnectionStatus.ERROR else FeedConnectionStatus.UNVERIFIED
                }
                MarketQuoteStreamStatus.INVALID -> {
                    quoteHealth = FeedConnectionStatus.INVALID
                    chartHealth = FeedConnectionStatus.UNVERIFIED
                }
            }
            refreshMessage = snapshot.message + " · 30s indicative snapshots · visual preview only"
        }
    }
    val refreshWorkspace: (String) -> Unit = { timeframe ->
        // Never leave another timeframe's candles visible while the new one loads.
        val cachedWorkspace = multiTimeframeState.workspaceFor(timeframe)
        val cachedCandles = cachedWorkspace?.candles.orEmpty()
        val cachedCandlesFresh = cachedCandles.lastOrNull()?.let { latest ->
            TimeframeFreshnessPolicy.isFresh(
                latestCandleTimestampMillis = latest.timestampMillis,
                nowEpochMillis = System.currentTimeMillis(),
                timeframe = timeframe
            )
        } ?: true
        candles = if (cachedCandlesFresh) cachedCandles else emptyList()
        analysisSnapshot = if (cachedCandlesFresh) cachedWorkspace?.analysis else null
        quoteHealth = cachedWorkspace?.quoteConnectionStatus ?: FeedConnectionStatus.UNAVAILABLE
        chartHealth = when {
            !cachedCandlesFresh -> FeedConnectionStatus.STALE
            cachedWorkspace == null -> FeedConnectionStatus.UNAVAILABLE
            else -> cachedWorkspace.chartConnectionStatus
        }
        refreshMessage = when {
            !cachedCandlesFresh -> "Cached candles are stale · refreshing $timeframe"
            cachedWorkspace != null ->
                "${cachedWorkspace.quoteStatus} · ${cachedWorkspace.chartStatus} · ${cachedWorkspace.analysisStatus}"
            else -> "Loading XAUUSD · $timeframe"
        }

        val requestId = ++refreshRequestId
        scope.launch {
            isRefreshing = true
            refreshMessage = "Refreshing XAUUSD · $timeframe"
            try {
                val updated = multiTimeframeLoader.refreshOne(
                    symbol = "XAUUSD",
                    timeframe = timeframe,
                    previous = multiTimeframeState
                )
                // Ignore an older response if the user has since selected another timeframe.
                if (requestId == refreshRequestId) {
                    val state = updated.workspaceFor(timeframe)
                    if (state != null) {
                        // Merge only this timeframe into the latest state so concurrent
                        // requests cannot overwrite workspaces completed by another request.
                        multiTimeframeState = multiTimeframeState.withWorkspace(timeframe, state)
                        candles = state.candles
                        analysisSnapshot = state.analysis
                        latestQuote = state.quote
                        quoteHealth = state.quoteConnectionStatus
                        chartHealth = state.chartConnectionStatus
                        refreshMessage = "${state.quoteStatus} · ${state.chartStatus} · ${state.analysisStatus}"
                    }
                    isRefreshing = false
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (requestId == refreshRequestId) {
                    refreshMessage = "Refresh failed · ${error.message ?: "Unexpected error"}"
                    chartHealth = FeedConnectionStatus.ERROR
                    isRefreshing = false
                }
            }
        }
    }
    val timeframes = listOf("1m", "5m", "15m", "30m", "1H", "1D")

    // Historical replay analysis uses the replay candle close as its evaluation clock.
    LaunchedEffect(replay?.currentIndex, selectedTimeframe) {
        val cursor = replay
        if (cursor == null) {
            replayAnalysis = null
        } else {
            replayAnalysis = null
            val replayEngine = BasicIctAnalysisEngine(
                nowMillis = { cursor.currentCandle.timestampMillis },
                maximumDataAgeMillis = Long.MAX_VALUE
            )
            val result = cursor.analyseCurrent("XAUUSD", selectedTimeframe, replayEngine)
            replayAnalysis = (result as? com.aurism.app.data.MarketDataResult.Success)?.value
        }
    }

    // Load the selected workspace once when the dashboard first opens.
    LaunchedEffect(Unit) {
        refreshWorkspace(selectedTimeframe)
    }
    LaunchedEffect(selectedTimeframe) {
        while (true) {
            delay(30_000L)
            refreshWorkspace(selectedTimeframe)
        }
    }

    Surface(Modifier.fillMaxSize(), color = Navy) {
        Scaffold(
            containerColor = Navy,
            topBar = {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("AURISM", color = White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("ICT MARKET ANALYSIS WORKSPACE", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = onExitWorkspace,
                            enabled = !isSigningOut,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                when {
                                    isSigningOut -> "Signing out…"
                                    isAuthenticated -> "Sign out"
                                    else -> "Exit workspace"
                                },
                                color = Muted,
                                fontSize = 11.sp
                            )
                        }
                        Surface(
                            color = Panel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .clickable(
                                    enabled = !isRefreshing,
                                    role = Role.Button
                                ) { refreshWorkspace(selectedTimeframe) }
                                .semantics {
                                    contentDescription = if (isRefreshing) "Refreshing market data" else "Refresh market data"
                                    stateDescription = if (isRefreshing) "In progress" else "Ready"
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = if (isRefreshing) Muted else White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                authStatusMessage?.let { message ->
                    Text(
                        message,
                        color = Color(0xFFFFC2C8),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                Text("Market overview", color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF172A42)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("EDUCATIONAL ANALYSIS ONLY", color = ElectricBlue, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(
                            "AURISM explains market structure and ICT concepts. It does not provide financial advice, guarantee outcomes, or place trades. Always verify data and analysis independently.",
                            color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                        )
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("XAUUSD  ·  GOLD", color = Muted, fontSize = 12.sp)
                        val feedHeadline = when {
                            quoteHealth == FeedConnectionStatus.CONNECTED && chartHealth == FeedConnectionStatus.CONNECTED ->
                                "Market data connected"
                            chartHealth == FeedConnectionStatus.CONNECTED ->
                                "Chart connected · quote unavailable"
                            quoteHealth == FeedConnectionStatus.CONNECTED && chartHealth == FeedConnectionStatus.UNVERIFIED ->
                                "Quote connected · snapshot preview available"
                            quoteHealth == FeedConnectionStatus.CONNECTED ->
                                "Quote connected · chart unavailable"
                            else -> "Market feed not connected"
                        }
                        Text(feedHeadline, color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        latestQuote?.let { quote ->
                            val formattedPrice = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.US)
                                .format(quote.last ?: 0.0)
                            val quoteTime = java.time.Instant.ofEpochMilli(quote.timestampMillis)
                                .atZone(java.time.ZoneId.systemDefault())
                                .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM · HH:mm:ss"))
                            Text(formattedPrice + " / troy oz", color = White, fontSize = 25.sp,
                                fontWeight = FontWeight.Bold)
                            Text("Indicative XAU/USD reference · $quoteTime", color = Muted, fontSize = 11.sp)
                        }
                        Text(
                            if (quoteHealth == FeedConnectionStatus.CONNECTED)
                                "Indicative mid-market reference price · not a broker quote. Snapshot-derived preview candles are separate from provider OHLC and excluded from ICT analysis."
                            else
                                "Waiting for a fresh XAUS reference update. Stale and unavailable values are not presented as live.",
                            color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                        )
                        Text(
                            "Source: XAUS · xaus.com",
                            color = ElectricBlue,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { uriHandler.openUri("https://xaus.com/api/") }
                        )
                        if (isRefreshing || quoteHealth == FeedConnectionStatus.ERROR ||
                            chartHealth == FeedConnectionStatus.ERROR || chartHealth == FeedConnectionStatus.UNVERIFIED) {
                            Text(
                                refreshMessage,
                                color = ElectricBlue,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                maxLines = 2
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FeedHealthChip(label = "QUOTE", status = quoteHealth, modifier = Modifier.weight(1f))
                            FeedHealthChip(label = "CHART", status = chartHealth, modifier = Modifier.weight(1f))
                        }
                    }
                }

                MarketSessionCard(snapshot = sessionSnapshot)

                Text("Chart workspace", color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("AURISM chart",
                            color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "XAUS indicative reference chart · unverified visual previews only; candle close status is not provider-confirmed.",
                            color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                        )
                            if (replay == null) {
                                Button(
                                    onClick = {
                                        val closed = candles.filter { it.isClosed }
                                        if (closed.isNotEmpty()) {
                                            replay = HistoricalCandleReplay.from(closed)
                                            chartResetViewKey += 1
                                        }
                                    },
                                    enabled = candles.any { it.isClosed },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Start historical replay", color = White) }
                            } else {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Navy),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("HISTORICAL REPLAY", color = ElectricBlue,
                                            fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Candle ${replay!!.currentIndex + 1} of ${replay!!.totalCandles} · " +
                                                java.text.SimpleDateFormat("dd MMM yyyy · HH:mm", java.util.Locale.getDefault())
                                                    .format(java.util.Date(replay!!.currentCandle.timestampMillis)),
                                            color = White, fontSize = 12.sp
                                        )
                                        if (replay!!.totalCandles > 1) {
                                            Slider(
                                                value = replay!!.currentIndex.toFloat(),
                                                onValueChange = { position ->
                                                    replay = replay?.seekToIndex(position.toInt())
                                                },
                                                valueRange = 0f..(replay!!.totalCandles - 1).toFloat(),
                                                steps = replay!!.totalCandles - 2,
                                                modifier = Modifier.fillMaxWidth().semantics {
                                                    contentDescription = "Historical replay timeline"
                                                    stateDescription = "Candle ${replay!!.currentIndex + 1} of ${replay!!.totalCandles}"
                                                }
                                            )
                                        } else {
                                            Text(
                                                "Only one closed candle is available in this replay.",
                                                color = Muted,
                                                fontSize = 10.sp
                                            )
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { replay = replay?.stepBack() },
                                                enabled = replay?.isAtStart == false,
                                                modifier = Modifier.weight(1f)) { Text("Previous") }
                                            Button(onClick = { replay = replay?.stepForward() },
                                                enabled = replay?.isAtEnd == false,
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)) {
                                                Text("Next candle", color = White)
                                            }
                                        }
                                        TextButton(onClick = {
                                            replay = null
                                            replayAnalysis = null
                                            chartResetViewKey += 1
                                        }, modifier = Modifier.align(Alignment.End)) {
                                            Text("Exit replay", color = Muted)
                                        }
                                        Text("ICT analysis uses closed candles up to this replay point only.",
                                            color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                                    }
                                }
                            }
                            AurismCandleChart(
                                candles = chartCandles,
                                maxVisibleCandles = selectedCandleCount,
                                analysisSnapshot = chartAnalysis,
                                chartTimeframe = selectedTimeframe,
                                resetViewKey = chartResetViewKey
                            )
                            Text("Candles visible", color = Muted, fontSize = 11.sp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                listOf(30, 60, 120, 200).forEach { count ->
                                    val selected = selectedCandleCount == count
                                    Surface(
                                        color = if (selected) ElectricBlue else Navy,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f).clickable(role = Role.RadioButton) { selectedCandleCount = count }
                                            .semantics { this.selected = selected; this.role = Role.RadioButton }
                                    ) {
                                        Text(
                                            "$count",
                                            color = White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(vertical = 9.dp),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                            TextButton(onClick = { chartResetViewKey += 1 }) {
                                Text("Reset chart view", color = ElectricBlue, fontSize = 11.sp)
                            }
                            Text(
                                "XAUS preview data only · candles are unconfirmed and excluded from ICT analysis. 4H is unavailable.",
                                color = Muted,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )

                    }
                }

                Text("Timeframe", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    timeframes.forEach { timeframe ->
                        val selected = selectedTimeframe == timeframe
                        Surface(color = if (selected) ElectricBlue else Panel, shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).clickable(role = Role.RadioButton) { selectedTimeframe = timeframe; replay = null; replayAnalysis = null; refreshWorkspace(timeframe) }
                                .semantics { this.selected = selected; this.role = Role.RadioButton }) {
                            Text(timeframe, color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 11.dp), textAlign = TextAlign.Center)
                        }
                    }
                }
                Text("Selected: $selectedTimeframe · XAUS preview intervals only", color = Muted, fontSize = 11.sp)
                Text(
                    "Loaded timeframe workspaces: ${multiTimeframeState.workspaces.keys.joinToString().ifEmpty { "none yet" }}",
                    color = Muted,
                    fontSize = 11.sp
                )

                Text("ICT workspace", color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                IctTile("Market structure", "BOS · CHoCH / MSS · displacement", "BOS, CHoCH and MSS detection implemented")
                IctTile("Liquidity", "Previous highs/lows · equal highs/lows", "Candidate swing and equal-level mapping implemented")
                IctAnalysisPanel(snapshot = chartAnalysis, selectedTimeframe = selectedTimeframe)
                IctTile("Analysis status", "Selected timeframe: $selectedTimeframe", "${candles.count { it.isClosed }} confirmed candles eligible for ICT · ${candles.count { !it.isClosed }} unconfirmed previews · ${analysisSnapshot?.availability ?: "Waiting for data"}")
                Text("Educational analysis workspace · Observations only · No trade execution", color = Muted, fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp))
            }
        }
    }
}

@Composable
private fun IctTile(title: String, subtitle: String, status: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 12.sp)
            Text(status, color = ElectricBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FeedHealthChip(
    label: String,
    status: FeedConnectionStatus,
    modifier: Modifier = Modifier
) {
    val statusColor = when (status) {
        FeedConnectionStatus.CONNECTED -> Color(0xFF35C98A)
        FeedConnectionStatus.STALE, FeedConnectionStatus.INVALID, FeedConnectionStatus.UNVERIFIED -> Color(0xFFFFB547)
        FeedConnectionStatus.UNAVAILABLE, FeedConnectionStatus.ERROR -> Color(0xFFFF6B78)
    }
    val statusLabel = when (status) {
        FeedConnectionStatus.CONNECTED -> "CONNECTED"
        FeedConnectionStatus.STALE -> "STALE"
        FeedConnectionStatus.INVALID -> "INVALID"
        FeedConnectionStatus.UNVERIFIED -> "UNVERIFIED"
        FeedConnectionStatus.UNAVAILABLE -> "NO DATA"
        FeedConnectionStatus.ERROR -> "ERROR"
    }
    Surface(
        color = statusColor.copy(alpha = 0.13f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = statusColor, shape = RoundedCornerShape(50.dp), modifier = Modifier.size(6.dp)) {}
            Text("$label · $statusLabel", color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}


@Composable
private fun MarketSessionCard(snapshot: MarketSessionSnapshot) {
    val nextOpenText = snapshot.nextSessionOpen?.format(
        java.time.format.DateTimeFormatter.ofPattern("EEE · HH:mm")
    ) ?: "Not available"
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("GLOBAL MARKET SESSIONS", color = Muted, fontSize = 10.sp, letterSpacing = 1.2.sp)
            Text(snapshot.statusLabel, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "Local time · ${snapshot.localTime.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))} · ${snapshot.displayZone.id}",
                color = Muted, fontSize = 11.sp
            )
            MarketSessionClock.sessions.forEach { session ->
                val isActive = session.name in snapshot.activeSessions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(session.name, color = White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(
                        if (isActive) "ACTIVE" else "CLOSED",
                        color = if (isActive) Color(0xFF35C98A) else Muted,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
            Text("Next session opens · $nextOpenText", color = ElectricBlue, fontSize = 11.sp)
            Text(
                "Approximate global FX/metal session windows. Informational only; not official venue hours or trade signals.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
        }
    }
}

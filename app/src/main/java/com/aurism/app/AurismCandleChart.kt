package com.aurism.app

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import com.aurism.app.data.Candle
import com.aurism.app.data.CandleInspection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ChartBackground = Color(0xFF081426)
private val ChartGrid = Color(0xFF263B55)
private val BullishCandle = Color(0xFF20C997)
private val BearishCandle = Color(0xFFFF647C)
private val ChartText = Color(0xFF9FB2C9)

/** Native OHLC chart. It never generates or substitutes market data. */
@Composable
fun AurismCandleChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier,
    maxVisibleCandles: Int = 60,
    analysisSnapshot: IctAnalysisSnapshot? = null,
    chartTimeframe: String = analysisSnapshot?.timeframe.orEmpty(), resetViewKey: Int = 0
) {
    require(maxVisibleCandles in 10..250) {
        "Visible candle count must be between 10 and 250"
    }
    var panOffset by remember { mutableIntStateOf(0) }
    var dragRemainder by remember { mutableFloatStateOf(0f) }
    var zoomFactor by remember { mutableFloatStateOf(1f) }
    var selectedCandleTimestampMillis by remember { mutableStateOf<Long?>(null) }
    val density = LocalDensity.current
    val plotLeftPx = with(density) { 8.dp.toPx() }
    val plotRightMarginPx = with(density) { 58.dp.toPx() }
    val effectiveVisibleCandles = ChartViewport.visibleCandleCount(maxVisibleCandles, zoomFactor)
    val maxPanOffset = ChartViewport.maxPanOffset(candles.size, effectiveVisibleCandles)

    // New candles should not unexpectedly reset the user's zoom or chart position.
    // Only clamp the horizontal offset when the available history or base window changes.
    LaunchedEffect(candles.size, maxVisibleCandles) {
        panOffset = panOffset.coerceIn(0, maxPanOffset)
    }

    // Switching timeframes starts at the newest candles, while retaining the user's zoom.
    LaunchedEffect(chartTimeframe) {
        panOffset = 0
        dragRemainder = 0f
        selectedCandleTimestampMillis = null
    }

    // A deliberate reset is the only action that returns the chart to its default view.
    LaunchedEffect(resetViewKey) {
        panOffset = 0
        dragRemainder = 0f
        zoomFactor = 1f
        selectedCandleTimestampMillis = null
    }
    val startIndex = (candles.size - effectiveVisibleCandles - panOffset).coerceAtLeast(0)
    val visibleCandles = candles.drop(startIndex).take(effectiveVisibleCandles)
    // Clear inspection state only when the selected candle leaves retained history.
    // Panning away keeps the timestamp so the selection returns if the user scrolls back.
    LaunchedEffect(selectedCandleTimestampMillis, candles) {
        val selectedTimestamp = selectedCandleTimestampMillis
        if (selectedTimestamp != null && candles.none { it.timestampMillis == selectedTimestamp }) {
            selectedCandleTimestampMillis = null
        }
    }
    val minPrice = visibleCandles.minOfOrNull { it.low }
    val maxPrice = visibleCandles.maxOfOrNull { it.high }
    val latestClose = visibleCandles.lastOrNull()?.close
    val overlayCount = analysisSnapshot
        ?.takeIf { canRenderIctOverlays(it, chartTimeframe) }
        ?.let { it.liquidityReferences.size + it.structureEvents.size } ?: 0
    val chartDescription = if (visibleCandles.isEmpty()) {
        "Candlestick chart for ${chartTimeframe.ifBlank { "selected timeframe" }}. Waiting for verified candle data."
    } else {
        "Candlestick chart for ${chartTimeframe.ifBlank { "selected timeframe" }}. " +
            "${visibleCandles.size} candles visible. High ${formatPrice(maxPrice)}. " +
            "Low ${formatPrice(minPrice)}. Latest visible close ${formatPrice(latestClose)}. " +
            "$overlayCount verified ICT reference overlays. " +
            (if (visibleCandles.lastOrNull()?.isClosed == false) "Latest candle is forming. " else "Latest candle is closed. ") +
            "Drag to pan; pinch or use zoom controls to zoom."
    }

    Box(
        modifier = modifier.fillMaxWidth().height(230.dp)
            .background(ChartBackground).padding(8.dp)
            .semantics { contentDescription = chartDescription }
            .pointerInput(candles, startIndex, visibleCandles.size, plotLeftPx, plotRightMarginPx) {
                detectTapGestures { tap ->
                    val tappedIndex = ChartViewport.candleIndexAtPoint(
                        x = tap.x,
                        y = tap.y,
                        plotLeft = plotLeftPx,
                        plotRight = size.width - plotRightMarginPx,
                        plotTop = with(density) { 27.dp.toPx() },
                        plotBottom = size.height - with(density) { 29.dp.toPx() },
                        visibleStartIndex = startIndex,
                        visibleCount = visibleCandles.size,
                        candleCount = candles.size
                    )
                    selectedCandleTimestampMillis = tappedIndex?.let { candles.getOrNull(it)?.timestampMillis }
                }
            }
            .pointerInput(candles.size, maxVisibleCandles) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val nextZoom = ChartViewport.normalizeZoomFactor(zoomFactor * zoomChange)
                    if (nextZoom != zoomFactor) {
                        zoomFactor = nextZoom
                        panOffset = ChartViewport.clampPanOffset(panOffset, candles.size, ChartViewport.visibleCandleCount(maxVisibleCandles, zoomFactor))
                        // The candle slot width changes with zoom; discard pixel remainder
                        // measured using the previous width to avoid a sudden pan jump.
                        dragRemainder = 0f
                    }
                    val visibleCount = ChartViewport.visibleCandleCount(maxVisibleCandles, zoomFactor)
                    val slotWidth = ChartViewport.slotWidthForPlot(
                        plotWidth = size.width - 66.dp.toPx(),
                        visibleCount = visibleCount
                    ) ?: return@detectTransformGestures
                    dragRemainder = ChartViewport.boundedDragRemainder(
                        currentRemainder = dragRemainder,
                        deltaPx = pan.x,
                        slotWidth = slotWidth,
                        candleCount = candles.size
                    )
                    val candleShift = ChartViewport.candleShiftForDrag(dragRemainder, slotWidth)
                    if (candleShift != 0) {
                        panOffset = ChartViewport.panBy(panOffset, candleShift, candles.size, visibleCount)
                        dragRemainder -= candleShift * slotWidth
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val left = 8.dp.toPx()
            val right = size.width - 58.dp.toPx()
            val top = 27.dp.toPx()
            val bottom = size.height - 29.dp.toPx()
            val plotWidth = right - left
            val plotHeight = bottom - top

            // Very narrow layouts can leave no drawable plot area after axis margins.
            // Skip drawing rather than deriving negative or non-finite candle geometry.
            if (!plotWidth.isFinite() || plotWidth <= 0f ||
                !plotHeight.isFinite() || plotHeight <= 0f
            ) return@Canvas

            if (visibleCandles.isNotEmpty()) {
                val low = minPrice ?: return@Canvas
                val high = maxPrice ?: return@Canvas
                val rawRange = high - low
                val chartRange = rawRange.takeIf { it > 0.0 }
                    ?: (kotlin.math.abs(high) * 0.001).coerceAtLeast(0.01)
                val chartLow = if (rawRange > 0.0) low else low - chartRange / 2.0
                val chartHigh = if (rawRange > 0.0) high else high + chartRange / 2.0
                // Finite candle prices can still overflow when their range is subtracted
                // or when a flat-price fallback range is expanded near Double.MAX_VALUE.
                if (!rawRange.isFinite() || !chartRange.isFinite() || chartRange <= 0.0 ||
                    !chartLow.isFinite() || !chartHigh.isFinite() || chartHigh <= chartLow
                ) return@Canvas
                val slotWidth = ChartViewport.slotWidthForPlot(plotWidth, visibleCandles.size)
                    ?: return@Canvas
                val bodyWidth = (slotWidth * 0.58f).coerceIn(2.dp.toPx(), 9.dp.toPx())

                val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.rgb(159, 178, 201)
                    textSize = 9.dp.toPx()
                    textAlign = Paint.Align.LEFT
                }

                for (i in 0..4) {
                    val y = top + plotHeight * i / 4f
                    drawLine(ChartGrid, Offset(left, y), Offset(right, y), 1.dp.toPx())
                    val price = ChartViewport.priceAtFraction(chartHigh, chartRange, i / 4.0)
                        ?: return@Canvas
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format(Locale.US, "%.2f", price),
                        right + 5.dp.toPx(),
                        y + axisPaint.textSize / 3f,
                        axisPaint
                    )
                }

                fun yFor(price: Double): Float =
                    bottom - (((price - chartLow) / chartRange).toFloat() * plotHeight)

                visibleCandles.forEachIndexed { index, candle ->
                    val x = left + slotWidth * (index + 0.5f)
                    val candleColor = when {
                        candle.close > candle.open -> BullishCandle
                        candle.close < candle.open -> BearishCandle
                        else -> ChartText
                    }
                    drawLine(candleColor, Offset(x, yFor(candle.high)), Offset(x, yFor(candle.low)), 1.4.dp.toPx())
                    val bodyTop = minOf(yFor(candle.open), yFor(candle.close))
                    val bodyBottom = maxOf(yFor(candle.open), yFor(candle.close))
                    val bodyHeight = (bodyBottom - bodyTop).coerceAtLeast(1.5.dp.toPx())
                    drawRect(candleColor, Offset(x - bodyWidth / 2f, bodyTop), Size(bodyWidth, bodyHeight))
                }

                // Highlight the selected candle with a crosshair for precise inspection.
                val selectedLocalIndex = visibleCandles.indexOfFirst { it.timestampMillis == selectedCandleTimestampMillis }
                if (selectedLocalIndex in visibleCandles.indices) {
                    val selectedX = left + slotWidth * (selectedLocalIndex + 0.5f)
                    val selectedY = yFor(visibleCandles[selectedLocalIndex].close)
                    val crosshair = Color(0xFFB8D8FF).copy(alpha = 0.85f)
                    val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                    drawLine(crosshair, Offset(selectedX, top), Offset(selectedX, bottom), 1.dp.toPx(), pathEffect = dash)
                    drawLine(crosshair.copy(alpha = 0.55f), Offset(left, selectedY), Offset(right, selectedY), 1.dp.toPx(), pathEffect = dash)
                    drawCircle(crosshair, radius = 3.dp.toPx(), center = Offset(selectedX, selectedY))
                }

                // Draw ICT reference zones only when the supplied analysis matches this chart.
                val overlaySnapshot = analysisSnapshot
                if (overlaySnapshot != null && canRenderIctOverlays(overlaySnapshot, chartTimeframe)) {
                    val levelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 9.dp.toPx()
                        typeface = android.graphics.Typeface.create(
                            android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD
                        )
                    }
                    overlaySnapshot.liquidityReferences.forEach { level ->
                        if (!matchesTimeframe(level.timeframe, overlaySnapshot.timeframe)) return@forEach
                        val zoneLow = level.zone.lowerPrice
                        val zoneHigh = level.zone.upperPrice
                        if (zoneHigh >= chartLow && zoneLow <= chartHigh) {
                            val levelColor = when (level.type) {
                                LiquidityType.PREVIOUS_HIGH -> android.graphics.Color.rgb(255, 194, 102)
                                LiquidityType.PREVIOUS_LOW -> android.graphics.Color.rgb(32, 201, 151)
                                LiquidityType.EQUAL_HIGHS -> android.graphics.Color.rgb(190, 145, 255)
                                LiquidityType.EQUAL_LOWS -> android.graphics.Color.rgb(85, 170, 255)
                            }
                            val yTop = yFor(zoneHigh)
                            val yBottom = yFor(zoneLow)
                            drawRect(
                                color = Color(levelColor).copy(alpha = 0.10f),
                                topLeft = Offset(left, yTop),
                                size = Size(plotWidth, (yBottom - yTop).coerceAtLeast(1.dp.toPx()))
                            )
                            drawLine(
                                color = Color(levelColor).copy(alpha = 0.9f),
                                start = Offset(left, (yTop + yBottom) / 2f),
                                end = Offset(right, (yTop + yBottom) / 2f),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                    floatArrayOf(4.dp.toPx(), 3.dp.toPx())
                                )
                            )
                            levelPaint.color = levelColor
                            val label = when (level.type) {
                                LiquidityType.PREVIOUS_HIGH -> "PREV HIGH"
                                LiquidityType.PREVIOUS_LOW -> "PREV LOW"
                                LiquidityType.EQUAL_HIGHS -> "EQH"
                                LiquidityType.EQUAL_LOWS -> "EQL"
                            }
                            drawContext.canvas.nativeCanvas.drawText(
                                label, left + 4.dp.toPx(),
                                (yTop - 3.dp.toPx()).coerceAtLeast(top + levelPaint.textSize),
                                levelPaint
                            )
                        }
                    }
                    overlaySnapshot.structureEvents.forEach { event ->
                        if (!matchesTimeframe(event.timeframe, overlaySnapshot.timeframe)) return@forEach
                        if (event.referencePrice in chartLow..chartHigh) {
                            val y = yFor(event.referencePrice)
                            drawLine(
                                color = Color(0xFF258BFF),
                                start = Offset(left, y),
                                end = Offset(right, y),
                                strokeWidth = 1.8.dp.toPx()
                            )
                            levelPaint.color = android.graphics.Color.rgb(37, 139, 255)
                            drawContext.canvas.nativeCanvas.drawText(
                                "${event.type} ${event.direction}",
                                left + 4.dp.toPx(),
                                (y - 4.dp.toPx()).coerceAtLeast(top + levelPaint.textSize),
                                levelPaint
                            )
                        }
                    }
                }

                latestClose?.let { close ->
                    val closeY = yFor(close)
                    drawLine(
                        color = ChartText.copy(alpha = 0.75f),
                        start = Offset(left, closeY),
                        end = Offset(right, closeY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                            floatArrayOf(5.dp.toPx(), 4.dp.toPx())
                        )
                    )
                }
            }
        }

        if (visibleCandles.isEmpty()) {
            Text("Waiting for verified candle data", color = ChartText, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center))
        } else {
            val selectedLocalIndex = visibleCandles.indexOfFirst { it.timestampMillis == selectedCandleTimestampMillis }
            val selectedCandle = visibleCandles.getOrNull(selectedLocalIndex)
            val selectedInspection = selectedCandle?.let(CandleInspection::from)
            val inspectionDescription = selectedCandle?.let { candle ->
                selectedInspection?.let { inspection ->
                    buildString {
                        append("Selected candle. ${inspection.direction.name.lowercase(Locale.US)}. ")
                        append(if (inspection.isClosed) "Closed. " else "Forming. ")
                        append("Open ${formatPrice(candle.open)}. High ${formatPrice(candle.high)}. ")
                        append("Low ${formatPrice(candle.low)}. Close ${formatPrice(candle.close)}. ")
                        append("Range ${formatPrice(inspection.range)}. Body ${formatPrice(inspection.body)}. ")
                        inspection.volume?.let { append("Volume ${String.format(Locale.US, "%.2f", it)}. ") }
                        append("Time ${formatTime(candle.timestampMillis)}.")
                    }
                }
            }
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().semantics(mergeDescendants = true) {
                    contentDescription = inspectionDescription ?: "No candle selected. Tap a candle to inspect OHLC. " +
                        "Visible close ${formatPrice(latestClose)}."
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    if (selectedCandle != null) {
                        val inspection = selectedInspection!!
                        val direction = inspection.direction.name
                        val directionColor = when (inspection.direction) {
                            CandleInspection.Direction.BULLISH -> BullishCandle
                            CandleInspection.Direction.BEARISH -> BearishCandle
                            CandleInspection.Direction.DOJI -> ChartText
                        }
                        Text(
                            "SELECTED · $direction · ${if (inspection.isClosed) "CLOSED" else "FORMING"}",
                            color = directionColor,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("O ${formatPrice(selectedCandle.open)}  H ${formatPrice(selectedCandle.high)}", color = ChartText, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text("L ${formatPrice(selectedCandle.low)}  C ${formatPrice(selectedCandle.close)}", color = ChartText, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "RANGE ${formatPrice(inspection.range)} · BODY ${formatPrice(inspection.body)}",
                            color = ChartText,
                            fontSize = 8.sp
                        )
                        inspection.volume?.let { volume ->
                            Text("VOLUME ${String.format(Locale.US, "%.2f", volume)}", color = ChartText, fontSize = 8.sp)
                        }
                        Text(formatTime(selectedCandle.timestampMillis), color = ChartText, fontSize = 8.sp)
                    } else {
                        Text("H  ${formatPrice(maxPrice)}", color = BullishCandle, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Text("L  ${formatPrice(minPrice)}", color = BearishCandle, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Text("Tap a candle to inspect OHLC", color = ChartText, fontSize = 8.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text("VISIBLE CLOSE", color = ChartText, fontSize = 9.sp)
                    Text(formatPrice(latestClose), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    val latestCandleIsForming = visibleCandles.lastOrNull()?.isClosed == false
                    Text(
                        if (latestCandleIsForming) "FORMING CANDLE" else "CLOSED CANDLE",
                        color = if (latestCandleIsForming) Color(0xFFFFB547) else ChartText,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Row(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
            ) {
                Text(formatTime(visibleCandles.first().timestampMillis), color = ChartText, fontSize = 9.sp)
                Text(formatTime(visibleCandles.last().timestampMillis), color = ChartText, fontSize = 9.sp)
            }
        }

        // Accessible history controls complement drag-to-pan and pinch/zoom gestures.
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 0.dp)
                .horizontalScroll(remember { androidx.compose.foundation.ScrollState(0) }),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val panStep = (effectiveVisibleCandles / 4).coerceAtLeast(1)
            if (selectedCandleTimestampMillis != null) {
                val visibleTimestamps = visibleCandles.map { it.timestampMillis }
                val previousTimestamp = selectedCandleTimestampMillis?.let {
                    ChartViewport.adjacentCandleTimestamp(visibleTimestamps, it, -1)
                }
                val nextTimestamp = selectedCandleTimestampMillis?.let {
                    ChartViewport.adjacentCandleTimestamp(visibleTimestamps, it, 1)
                }
                Surface(
                    modifier = Modifier.size(48.dp)
                        .clickable(enabled = previousTimestamp != null, role = Role.Button) {
                            selectedCandleTimestampMillis = previousTimestamp
                        }
                        .semantics { contentDescription = "Inspect previous visible candle" },
                    color = ChartGrid,
                    shape = RoundedCornerShape(7.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("←", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    modifier = Modifier.size(48.dp)
                        .clickable(enabled = nextTimestamp != null, role = Role.Button) {
                            selectedCandleTimestampMillis = nextTimestamp
                        }
                        .semantics { contentDescription = "Inspect next visible candle" },
                    color = ChartGrid,
                    shape = RoundedCornerShape(7.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("→", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    modifier = Modifier.size(48.dp)
                        .clickable(role = Role.Button) {
                            selectedCandleTimestampMillis = null
                        }
                        .semantics { contentDescription = "Clear selected candle inspection" },
                    color = ChartGrid,
                    shape = RoundedCornerShape(7.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("×", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Surface(
                modifier = Modifier.size(48.dp)
                    .clickable(enabled = panOffset < maxPanOffset, role = Role.Button) {
                        panOffset = ChartViewport.panBy(panOffset, panStep, candles.size, effectiveVisibleCandles)
                        dragRemainder = 0f
                    }
                    .semantics { contentDescription = "Show older candles" },
                color = ChartGrid,
                shape = RoundedCornerShape(7.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("‹", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                modifier = Modifier.size(48.dp)
                    .clickable(enabled = panOffset > 0, role = Role.Button) {
                        panOffset = ChartViewport.panBy(panOffset, -panStep, candles.size, effectiveVisibleCandles)
                        dragRemainder = 0f
                    }
                    .semantics { contentDescription = "Show newer candles" },
                color = ChartGrid,
                shape = RoundedCornerShape(7.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("›", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                modifier = Modifier.size(48.dp)
                    .clickable(enabled = panOffset > 0, role = Role.Button) {
                        panOffset = 0
                        dragRemainder = 0f
                    }
                    .semantics { contentDescription = "Jump to latest candles" },
                color = ChartGrid,
                shape = RoundedCornerShape(7.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("»", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                modifier = Modifier.size(48.dp)
                    .clickable(role = Role.Button) {
                        zoomFactor = ChartViewport.normalizeZoomFactor(zoomFactor / 1.25f)
                        // The slot width changed; discard any pixel remainder from the old scale.
                        dragRemainder = 0f
                        val visibleCount = ChartViewport.visibleCandleCount(maxVisibleCandles, zoomFactor)
                        panOffset = ChartViewport.clampPanOffset(panOffset, candles.size, visibleCount)
                    }
                    .semantics { contentDescription = "Zoom out" },
                color = ChartGrid,
                shape = RoundedCornerShape(7.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("−", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                modifier = Modifier.size(48.dp)
                    .clickable(role = Role.Button) {
                        zoomFactor = ChartViewport.normalizeZoomFactor(zoomFactor * 1.25f)
                        // The slot width changed; discard any pixel remainder from the old scale.
                        dragRemainder = 0f
                        val visibleCount = ChartViewport.visibleCandleCount(maxVisibleCandles, zoomFactor)
                        panOffset = ChartViewport.clampPanOffset(panOffset, candles.size, visibleCount)
                    }
                    .semantics { contentDescription = "Zoom in" },
                color = ChartGrid,
                shape = RoundedCornerShape(7.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun formatPrice(value: Double?): String =
    value?.let { String.format(Locale.US, "%.2f", it) } ?: "—"

private fun formatTime(timestampMillis: Long): String =
    SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date(timestampMillis))

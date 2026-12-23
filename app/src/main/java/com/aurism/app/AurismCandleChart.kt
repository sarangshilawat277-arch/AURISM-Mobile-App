package com.aurism.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurism.app.data.Candle

private val ChartBackground = Color(0xFF081426)
private val ChartGrid = Color(0xFF263B55)
private val BullishCandle = Color(0xFF20C997)
private val BearishCandle = Color(0xFFFF647C)
private val ChartText = Color(0xFF9FB2C9)

/**
 * Native OHLC chart surface. It renders only candles supplied by the caller;
 * an empty list remains an honest waiting state rather than synthetic data.
 */
@Composable
fun AurismCandleChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(230.dp)
            .background(ChartBackground)
            .padding(8.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val left = 8.dp.toPx()
            val right = size.width - 8.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 8.dp.toPx()
            val plotWidth = right - left
            val plotHeight = bottom - top

            for (i in 0..4) {
                val y = top + plotHeight * i / 4f
                drawLine(
                    color = ChartGrid,
                    start = Offset(left, y),
                    end = Offset(right, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (candles.isNotEmpty()) {
                val minPrice = candles.minOf { it.low }
                val maxPrice = candles.maxOf { it.high }
                val range = (maxPrice - minPrice).takeIf { it > 0.0 } ?: 1.0
                val slotWidth = plotWidth / candles.size
                val bodyWidth = (slotWidth * 0.58f).coerceAtLeast(2.dp.toPx())

                fun yFor(price: Double): Float =
                    bottom - (((price - minPrice) / range).toFloat() * plotHeight)

                candles.forEachIndexed { index, candle ->
                    val x = left + slotWidth * (index + 0.5f)
                    val color = if (candle.close >= candle.open) BullishCandle else BearishCandle
                    drawLine(
                        color = color,
                        start = Offset(x, yFor(candle.high)),
                        end = Offset(x, yFor(candle.low)),
                        strokeWidth = 1.4.dp.toPx()
                    )
                    val bodyTop = minOf(yFor(candle.open), yFor(candle.close))
                    val bodyBottom = maxOf(yFor(candle.open), yFor(candle.close))
                    val bodyHeight = (bodyBottom - bodyTop).coerceAtLeast(1.5.dp.toPx())
                    drawRect(
                        color = color,
                        topLeft = Offset(x - bodyWidth / 2f, bodyTop),
                        size = Size(bodyWidth, bodyHeight)
                    )
                }
            }
        }

        if (candles.isEmpty()) {
            Text(
                text = "Waiting for verified candle data",
                color = ChartText,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

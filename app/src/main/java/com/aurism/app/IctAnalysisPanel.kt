package com.aurism.app

import android.content.Intent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val AnalysisPanelBackground = Color(0xFF11233B)
private val AnalysisPanelPrimary = Color(0xFFF4F8FF)
private val AnalysisPanelMuted = Color(0xFF9FB2C9)
private val AnalysisPanelAccent = Color(0xFF258BFF)
private val AnalysisPanelPositive = Color(0xFF20C997)
private val AnalysisPanelWarning = Color(0xFFFFC266)

/**
 * Data-driven presentation for an analysis snapshot.
 *
 * A null snapshot is an explicit unavailable state; the panel never inserts
 * example prices, inferred events, or placeholder signals.
 */
@Composable
fun IctAnalysisPanel(
    snapshot: IctAnalysisSnapshot?,
    selectedTimeframe: String,
    modifier: Modifier = Modifier
) {
    var showMethodDetails by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AnalysisPanelBackground),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(
                text = "ICT analysis",
                color = AnalysisPanelPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            val displaySnapshot = snapshot?.takeIf {
                canRenderIctOverlays(it, selectedTimeframe)
            }
            val currentEvents = displaySnapshot?.structureEvents
                ?.filter { matchesTimeframe(it.timeframe, selectedTimeframe) }
                .orEmpty()
            val currentLiquidity = displaySnapshot?.liquidityReferences
                ?.filter { matchesTimeframe(it.timeframe, selectedTimeframe) }
                .orEmpty()

            if (displaySnapshot == null) {
                if (snapshot != null) {
                    Text(
                        text = if (!matchesTimeframe(snapshot.timeframe, selectedTimeframe))
                            "Waiting for $selectedTimeframe analysis"
                        else "Analysis unavailable · ${snapshot.availability}",
                        color = AnalysisPanelWarning,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "No current ${selectedTimeframe} snapshot",
                    color = AnalysisPanelAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Structure events and liquidity levels stay hidden until validated, closed candles are available for this timeframe.",
                    color = AnalysisPanelMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            } else {
                Text(
                    text = "${displaySnapshot.symbol} · ${displaySnapshot.timeframe} · ${displaySnapshot.availability}",
                    color = AnalysisPanelAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                if (currentEvents.isEmpty()) {
                    Text(
                        text = "No qualifying structure event on the latest closed candle.",
                        color = AnalysisPanelMuted,
                        fontSize = 12.sp
                    )
                } else {
                    currentEvents.forEach { event ->
                        Text(
                            text = "${event.type} · ${event.direction}",
                            color = AnalysisPanelPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Reference level: ${formatAnalysisPrice(event.referencePrice)}",
                            color = AnalysisPanelMuted,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "Close confirmation: ${if (event.closeConfirmed) "Confirmed" else "Not confirmed"}",
                            color = if (event.closeConfirmed) AnalysisPanelPositive else AnalysisPanelWarning,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Displacement: ${if (event.displacementConfirmed) "Confirmed" else "Not confirmed"}",
                            color = if (event.displacementConfirmed) AnalysisPanelPositive else AnalysisPanelWarning,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = event.explanation,
                            color = AnalysisPanelMuted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }

                Text(
                    text = "Candidate liquidity references: ${currentLiquidity.size}",
                    color = AnalysisPanelPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                currentLiquidity.forEach { level ->
                    val lower = formatAnalysisPrice(level.zone.lowerPrice)
                    val upper = formatAnalysisPrice(level.zone.upperPrice)
                    val range = if (level.zone.lowerPrice == level.zone.upperPrice) lower else "$lower–$upper"
                    Text(
                        text = "${level.type}: $range",
                        color = AnalysisPanelMuted,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "Liquidity levels are candidate references derived from candle structure, not confirmed resting orders.",
                    color = AnalysisPanelMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
                displaySnapshot.notes.forEach { note ->
                    Text(
                        text = note,
                        color = AnalysisPanelMuted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            if (displaySnapshot != null) {
                Button(
                    onClick = {
                        val report = formatIctAnalysisReport(displaySnapshot, java.time.ZoneId.systemDefault())
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "AURISM ${displaySnapshot.symbol} ${displaySnapshot.timeframe} ICT report")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share analysis report"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AnalysisPanelAccent)
                ) {
                    Text("Share analysis report", color = AnalysisPanelPrimary, fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                text = if (showMethodDetails) "−  How AURISM labels structure" else "+  How AURISM labels structure",
                modifier = Modifier.fillMaxWidth().clickable { showMethodDetails = !showMethodDetails }.padding(vertical = 4.dp),
                color = AnalysisPanelAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (showMethodDetails) {
                Text("Confirmed swings use two candles on each side. A swing is not considered confirmed until the two right-side candles have closed.", color = AnalysisPanelMuted, fontSize = 11.sp, lineHeight = 16.sp)
                Text("Displacement uses a first-pass body-size rule: latest candle body at least 1.5× the average body of the prior 10 candles.", color = AnalysisPanelMuted, fontSize = 11.sp, lineHeight = 16.sp)
                Text("BOS: candle body closes beyond a confirmed swing in the same direction, with displacement. CHoCH: opposing structure break without qualifying displacement after an established directional sequence. MSS: that opposing break with displacement.", color = AnalysisPanelMuted, fontSize = 11.sp, lineHeight = 16.sp)
                Text("These are simplified, configurable research rules—not universal ICT definitions. Results depend on the quality and timeframe of source candles. Candidate liquidity levels are not verified orders; nothing here is a trade instruction.", color = AnalysisPanelWarning, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    }
}

private fun formatAnalysisPrice(price: Double): String =
    String.format(Locale.US, "%.2f", price)

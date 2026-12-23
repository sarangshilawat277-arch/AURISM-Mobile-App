package com.aurism.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
        setContent { MaterialTheme { AURISMDashboard() } }
    }
}

@Composable
fun AURISMDashboard() {
    var selectedTimeframe by remember { mutableStateOf("15m") }
    var refreshMessage by remember { mutableStateOf("Data provider not connected") }
    val timeframes = listOf("1m", "5m", "15m", "1H", "4H", "1D")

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
                        Text("ICT DAY TRADING ASSISTANT", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                    }
                    Button(
                        onClick = { refreshMessage = "Refresh requested · connect a data provider to load prices" },
                        colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        Text(" Refresh")
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Market overview", color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("XAUUSD  ·  GOLD", color = Muted, fontSize = 12.sp)
                        Text("Market feed not connected", color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("No live price is displayed until a permitted market-data source is configured.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                        Text(refreshMessage, color = ElectricBlue, fontSize = 11.sp)
                    }
                }

                Text("Chart timeframe", color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    timeframes.forEach { timeframe ->
                        val selected = selectedTimeframe == timeframe
                        Surface(
                            color = if (selected) ElectricBlue else Panel,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).clickable { selectedTimeframe = timeframe }
                        ) {
                            Text(
                                timeframe,
                                color = White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 11.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
                Text("Selected: $selectedTimeframe · Chart will load when data is connected", color = Muted, fontSize = 11.sp)

                Text("ICT workspace", color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                IctTile("Market structure", "BOS · CHoCH / MSS · displacement", "Awaiting chart data")
                IctTile("Liquidity", "Previous highs/lows · equal highs/lows", "Awaiting chart data")
                IctTile("Trade setup", "Context · confirmation · risk review", "No setup evaluated")
                Text("Educational decision-support only · No trade execution", color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp))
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

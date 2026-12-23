package com.aurism.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
                        onClick = { },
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
                    Column(Modifier.padding(18.dp)) {
                        Text("XAUUSD  ·  GOLD", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("Market feed not connected", color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("Live prices and charts will appear after a permitted data source is configured.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
                Text("ICT workspace", color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                IctTile("Market structure", "BOS · CHoCH / MSS · displacement", "Awaiting chart data")
                IctTile("Liquidity", "Previous highs/lows · equal highs/lows", "Awaiting chart data")
                IctTile("Trade setup", "Context · confirmation · risk review", "No setup evaluated")
                Spacer(Modifier.height(8.dp))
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

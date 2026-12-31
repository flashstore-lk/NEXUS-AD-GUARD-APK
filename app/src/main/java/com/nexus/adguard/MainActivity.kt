package com.nexus.adguard

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexus.adguard.monitor.NetworkViewModel
import com.nexus.adguard.vpn.AdGuardVpnService
import kotlinx.coroutines.delay

private val Bg = Color(0xFF070B14)
private val Panel = Color(0xFF111B2B)
private val Cyan = Color(0xFF00E5FF)
private val Violet = Color(0xFF9B6DFF)
private val Green = Color(0xFF38E879)
private val Muted = Color(0xFF91A4BE)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexusRoot() }
    }
}

@Composable
private fun NexusRoot() {
    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1900); showSplash = false }
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan, secondary = Violet, background = Bg, surface = Panel
    )) {
        if (showSplash) NexusSplash() else NexusMainScreen()
    }
}

@Composable
private fun NexusSplash() {
    val infinite = rememberInfiniteTransition(label = "splash")
    val pulse by infinite.animateFloat(
        initialValue = 0.92f, targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val rotation by infinite.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing)),
        label = "rotation"
    )
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF10233C), Bg))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { 0.72f },
                    modifier = Modifier.fillMaxSize().rotate(rotation),
                    color = Cyan, strokeWidth = 2.dp, trackColor = Violet.copy(alpha = 0.18f)
                )
                Surface(
                    modifier = Modifier.size(116.dp).scale(pulse),
                    shape = RoundedCornerShape(30.dp),
                    color = Color(0xFF102B43),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Cyan)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Shield, null, tint = Cyan, modifier = Modifier.size(76.dp))
                        Text("N", color = Color.White, fontSize = 39.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("NEXUS", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
            Text("AD GUARD", color = Cyan, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Spacer(Modifier.height(10.dp))
            Text("PRIVACY  •  NETWORK INTELLIGENCE", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(28.dp))
            LinearProgressIndicator(
                modifier = Modifier.width(150.dp).height(3.dp),
                color = Cyan, trackColor = Violet.copy(alpha = 0.2f)
            )
            Spacer(Modifier.height(9.dp))
            Text("INITIALIZING SECURE INTERFACE", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun NexusMainScreen(vm: NetworkViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var tab by remember { mutableStateOf("HOME") }
    var protectionInfo by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val vpnConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (it.resultCode == Activity.RESULT_OK) {
            context.startForegroundService(
                Intent(context, AdGuardVpnService::class.java).setAction(AdGuardVpnService.ACTION_START)
            )
        }
    }

    LaunchedEffect(Unit) { vm.refresh() }

    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                listOf("HOME", "NETWORK", "FILTERS", "SETTINGS").forEach { item ->
                    NavigationBarItem(
                        selected = tab == item, onClick = { tab = item },
                        icon = {
                            Icon(when (item) {
                                "NETWORK" -> Icons.Default.NetworkCheck
                                "FILTERS" -> Icons.Default.FilterAlt
                                "SETTINGS" -> Icons.Default.Settings
                                else -> Icons.Default.Shield
                            }, contentDescription = item)
                        },
                        label = { Text(item, fontSize = 9.sp) }
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding)
                .background(Brush.verticalGradient(listOf(Color(0xFF0C1930), Bg))),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NEXUS", color = Cyan, fontSize = 12.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                        Text("AD GUARD", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                        Text("BLOCK ADS  •  PROTECT PRIVACY  •  ANALYZE NETWORK", color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
                    }
                    Icon(Icons.Default.Security, null, tint = Cyan, modifier = Modifier.size(42.dp))
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Shield, null, tint = Cyan, modifier = Modifier.size(58.dp))
                        Text("AD PROTECTION", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("VPN filtering engine not enabled in this build", color = Muted, fontSize = 10.sp)
                        Text("NOT ACTIVE", color = Violet, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Button(onClick = { protectionInfo = !protectionInfo }) {
                            Text("VIEW PROTECTION STATUS")
                        }
                        if (protectionInfo) Text(
                            "The VPN service and domain rules are scaffolding only. No traffic is currently filtered.",
                            color = Muted, fontSize = 11.sp
                        )
                    }
                }
            }
            item {
                Text("NETWORK OVERVIEW", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("CONNECTION", state.networkType, Modifier.weight(1f))
                    MetricCard("LINK DOWN", state.downlinkKbps?.let { "${it / 1000.0} Mbps" } ?: "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("LINK UP", state.uplinkKbps?.let { "${it / 1000.0} Mbps" } ?: "—", Modifier.weight(1f))
                    MetricCard("SIGNAL LEVEL", state.signalLevel?.let { "$it / 4" } ?: "Not exposed", Modifier.weight(1f))
                }
                Text("Android link bandwidth is an estimate, not a measured speed test. Signal details vary by device and Android version.", color = Muted, fontSize = 10.sp)
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("CONNECTION DIAGNOSTICS", color = Cyan, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(7.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("HTTPS response time", color = Color.White)
                                Text(state.latencyText, color = Muted, fontSize = 12.sp)
                            }
                            Button(onClick = { vm.runLatencyTest() }, enabled = !state.testing) {
                                Text(if (state.testing) "TESTING" else "TEST")
                            }
                        }
                        state.error?.let { Text(it, color = Color(0xFFFF8A8A), fontSize = 11.sp) }
                        Text("A single endpoint response-time check; not a carrier speed guarantee.", color = Muted, fontSize = 10.sp)
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("SMART TOOLS", color = Cyan, fontWeight = FontWeight.Bold)
                        ToolRow("Ad & tracker filtering", "VPN DNS engine integration pending", Icons.Default.Block)
                        ToolRow("DNS optimizer", "Provider comparison planned", Icons.Default.Dns)
                        ToolRow("Signal monitor", "Read-only network indicators", Icons.Default.SignalCellularAlt)
                        ToolRow("Network stability", "Latency diagnostics available", Icons.Default.MonitorHeart)
                    }
                }
            }
            item {
                OutlinedButton(onClick = { vm.refresh() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(8.dp)); Text("REFRESH NETWORK STATUS")
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(15.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = Cyan, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ToolRow(title: String, detail: String, icon: ImageVector) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Cyan)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Muted, fontSize = 11.sp)
        }
    }
}

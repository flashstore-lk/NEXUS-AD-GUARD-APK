package com.nexus.adguard

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexus.adguard.monitor.NetworkViewModel
import com.nexus.adguard.vpn.AdGuardVpnService
import kotlinx.coroutines.delay

private val Bg = Color(0xFF050D19)
private val Panel = Color(0xFF101E31)
private val Cyan = Color(0xFF58DFFF)
private val Blue = Color(0xFF238BFF)
private val Muted = Color(0xFF9AAFC8)
private val Green = Color(0xFF57E6B1)
private val Amber = Color(0xFFFFC46B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Cyan, background = Bg, surface = Panel)) { MainScreen() } }
    }
}

@Composable
private fun MainScreen(vm: NetworkViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(false) }
    var blocked by remember { mutableLongStateOf(0L) }
    var allowed by remember { mutableLongStateOf(0L) }

    fun refreshStats() {
        val p = context.getSharedPreferences("nexus_filter_stats", android.content.Context.MODE_PRIVATE)
        active = p.getBoolean("running", false)
        blocked = p.getLong("blocked", 0L)
        allowed = p.getLong("allowed", 0L)
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            context.startForegroundService(Intent(context, AdGuardVpnService::class.java).setAction(AdGuardVpnService.ACTION_START))
        }
    }

    LaunchedEffect(Unit) { vm.refresh(); refreshStats() }
    LaunchedEffect(Unit) { while (true) { refreshStats(); delay(1000) } }

    Scaffold(containerColor = Bg, bottomBar = {
        NavigationBar(containerColor = Panel) {
            listOf("HOME", "NETWORK", "FILTERS", "SETTINGS").forEachIndexed { i, name ->
                NavigationBarItem(
                    selected = tab == i, onClick = { tab = i },
                    icon = { Icon(listOf(Icons.Default.Shield, Icons.Default.NetworkCheck, Icons.Default.FilterAlt, Icons.Default.Settings)[i], contentDescription = name) },
                    label = { Text(name, fontSize = 9.sp) }
                )
            }
        }
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).background(Brush.verticalGradient(listOf(Color(0xFF0B2038), Bg))),
            contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.nexus_logo), "NEXUS AD GUARD logo", Modifier.size(78.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("NEXUS", color = Cyan, fontSize = 13.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                        Text("AD GUARD", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        Text("LOCAL DNS • PRIVACY • NETWORK", color = Muted, fontSize = 9.sp)
                    }
                }
            }
            when (tab) {
                0 -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                val pulse = rememberInfiniteTransition(label = "pulse")
                                val glow by pulse.animateFloat(0.72f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "glow")
                                Icon(Icons.Default.Shield, null, tint = if (active) Green else Cyan, modifier = Modifier.size(58.dp).alpha(if (active) glow else 1f))
                                Text(if (active) "PROTECTION ACTIVE" else "PROTECTION OFF", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(if (active) "Local DNS filter is running" else "Enable local DNS filtering", color = if (active) Green else Amber, fontSize = 12.sp)
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        if (active) context.startService(Intent(context, AdGuardVpnService::class.java).setAction(AdGuardVpnService.ACTION_STOP))
                                        else {
                                            val prepare = VpnService.prepare(context)
                                            if (prepare == null) context.startForegroundService(Intent(context, AdGuardVpnService::class.java).setAction(AdGuardVpnService.ACTION_START))
                                            else consent.launch(prepare)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = if (active) Color(0xFF9B354C) else Blue),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(if (active) "STOP PROTECTION" else "ENABLE PROTECTION") }
                                Text("DNS filtering only. HTTPS content is not decrypted or inspected.", color = Muted, fontSize = 10.sp)
                            }
                        }
                    }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Metric("BLOCKED", blocked.toString(), Modifier.weight(1f))
                        Metric("ALLOWED", allowed.toString(), Modifier.weight(1f))
                    } }
                    item { Metric("CONNECTION", state.networkType, Modifier.fillMaxWidth()) }
                    item { Info("FILTER COVERAGE", "Starter blocklist • IPv4/IPv6 UDP DNS parsing • NXDOMAIN responses",
                        "DNS-over-TCP, full fragment reassembly and encrypted DNS bypass protection are not yet implemented.") }
                }
                1 -> {
                    item { Metric("CONNECTION", state.networkType, Modifier.fillMaxWidth()) }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Metric("LINK DOWN", state.downlinkKbps?.let { "%.2f Mbps".format(it / 1000.0) } ?: "—", Modifier.weight(1f))
                        Metric("LINK UP", state.uplinkKbps?.let { "%.2f Mbps".format(it / 1000.0) } ?: "—", Modifier.weight(1f))
                    } }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("HTTPS RESPONSE TIME", color = Cyan, fontWeight = FontWeight.Bold)
                                Text(state.latencyText, color = Color.White, fontSize = 22.sp)
                                state.error?.let { Text(it, color = Amber, fontSize = 11.sp) }
                                Button(onClick = { vm.runLatencyTest() }, enabled = !state.testing) { Text(if (state.testing) "TESTING…" else "RUN TEST") }
                                OutlinedButton(onClick = { vm.refresh() }) { Text("REFRESH NETWORK") }
                            }
                        }
                    }
                }
                2 -> {
                    item { Info("DNS FILTER ENGINE",
                        "Matching UDP DNS names are blocked locally; other DNS queries are forwarded to Cloudflare 1.1.1.1.",
                        "Apps using their own encrypted DNS, DNS-over-TCP or non-DNS ad delivery may bypass this starter filter.") }
                    item { Metric("BLOCKED DNS", blocked.toString(), Modifier.fillMaxWidth()) }
                    item { Metric("ALLOWED DNS", allowed.toString(), Modifier.fillMaxWidth()) }
                }
                else -> {
                    item { Info("APPLICATION", "NEXUS AD GUARD • Version 0.8.0\nMinimum Android 10 • Target SDK 35",
                        "Experimental local DNS filter. Not a complete system-wide ad blocker.") }
                    item {
                        OutlinedButton(onClick = {
                            context.getSharedPreferences("nexus_filter_stats", android.content.Context.MODE_PRIVATE).edit()
                                .putLong("blocked", 0L).putLong("allowed", 0L).apply()
                            blocked = 0L; allowed = 0L
                        }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(8.dp)); Text("RESET STATISTICS") }
                    }
                }
            }
            item { Text("NEXUS AD GUARD • ANDROID 10+", color = Muted, fontSize = 9.sp) }
        }
    }
}

@Composable
private fun Metric(title: String, value: String, modifier: Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(title, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
            Text(value, color = Cyan, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        }
    }
}

@Composable
private fun Info(title: String, body: String, note: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = Cyan, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(body, color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Text(note, color = Amber, fontSize = 10.sp)
        }
    }
}

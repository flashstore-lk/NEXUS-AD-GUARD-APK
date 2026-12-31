package com.nexus.adguard

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexus.adguard.monitor.NetworkViewModel
import com.nexus.adguard.vpn.AdGuardVpnService

private val Bg = Color(0xFF070B14)
private val Panel = Color(0xFF111B2B)
private val Cyan = Color(0xFF00E5FF)
private val Violet = Color(0xFF9B6DFF)
private val Muted = Color(0xFF91A4BE)
private val Amber = Color(0xFFFFC46B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { NexusApp() } }
}

@Composable
private fun NexusApp() {
    MaterialTheme(colorScheme = darkColorScheme(primary = Cyan, secondary = Violet, background = Bg, surface = Panel)) {
        MainScreen()
    }
}

@Composable
private fun MainScreen(vm: NetworkViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var active by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            context.startForegroundService(Intent(context, AdGuardVpnService::class.java).setAction(AdGuardVpnService.ACTION_START))
            active = true
        }
    }
    LaunchedEffect(Unit) { vm.refresh() }
    Scaffold(containerColor = Bg, bottomBar = {
        NavigationBar(containerColor = Panel) {
            listOf("HOME", "NETWORK", "FILTERS", "SETTINGS").forEachIndexed { index, label ->
                NavigationBarItem(selected = tab == index, onClick = { tab = index },
                    icon = { Icon(listOf(Icons.Default.Shield, Icons.Default.NetworkCheck, Icons.Default.FilterAlt, Icons.Default.Settings)[index], null) },
                    label = { Text(label, fontSize = 9.sp) })
            }
        }
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).background(Brush.verticalGradient(listOf(Color(0xFF0C1930), Bg))),
            contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Column {
                    Text("NEXUS", color = Cyan, fontSize = 12.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                    Text("AD GUARD", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("LOCAL DNS FILTERING • PRIVACY • NETWORK", color = Muted, fontSize = 9.sp)
                }
            }
            when (tab) {
                0 -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Shield, null, tint = Cyan, modifier = Modifier.size(54.dp))
                                Text(if (active) "DNS FILTER START REQUESTED" else "DNS PROTECTION", color = Color.White, fontWeight = FontWeight.Bold)
                                Text(if (active) "VPN permission granted; service starting" else "Enable local DNS filtering", color = if (active) Cyan else Amber, fontSize = 12.sp)
                                Button(onClick = {
                                    if (active) {
                                        context.startService(Intent(context, AdGuardVpnService::class.java).setAction(AdGuardVpnService.ACTION_STOP))
                                        active = false
                                    } else {
                                        val prepare = VpnService.prepare(context)
                                        if (prepare == null) {
                                            context.startForegroundService(Intent(context, AdGuardVpnService::class.java).setAction(AdGuardVpnService.ACTION_START))
                                            active = true
                                        } else consent.launch(prepare)
                                    }
                                }) { Text(if (active) "STOP FILTER" else "ENABLE FILTER") }
                                Text("DNS filtering only. Some ads use first-party domains and may not be blocked.", color = Muted, fontSize = 10.sp)
                            }
                        }
                    }
                    item { MetricCard("CONNECTION", state.networkType, "ANDROID 10+") }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("INCLUDED FILTERING", color = Cyan, fontWeight = FontWeight.Bold)
                                Text("Starter domain rules • UDP DNS interception • IPv4/IPv6 basic packet support", color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
                1 -> {
                    item { MetricCard("CONNECTION", state.networkType, "CURRENT NETWORK") }
                    item { MetricCard("LINK DOWN", state.downlinkKbps?.let { "%.2f Mbps".format(it / 1000.0) } ?: "—", "ANDROID ESTIMATE") }
                    item { MetricCard("LINK UP", state.uplinkKbps?.let { "%.2f Mbps".format(it / 1000.0) } ?: "—", "ANDROID ESTIMATE") }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("HTTPS RESPONSE TIME", color = Cyan, fontWeight = FontWeight.Bold)
                                Text(state.latencyText, color = Color.White)
                                state.error?.let { Text(it, color = Amber, fontSize = 11.sp) }
                                Button(onClick = { vm.runLatencyTest() }, enabled = !state.testing) { Text(if (state.testing) "TESTING…" else "RUN TEST") }
                                OutlinedButton(onClick = { vm.refresh() }) { Text("REFRESH NETWORK") }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("DNS FILTER ENGINE", color = Cyan, fontWeight = FontWeight.Bold)
                                Text("Local blocklist rules are applied to intercepted UDP DNS queries. TCP DNS, encrypted DNS inside apps, and non-DNS ad delivery are not filtered by this initial engine.", color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                    item { MetricCard("RULESET", "Starter list", "Bundled in assets/hosts.txt") }
                }
                else -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("APPLICATION SETTINGS", color = Cyan, fontWeight = FontWeight.Bold)
                                Text("Version 0.6.0 • Minimum Android 10 • Target SDK 35", color = Color.White)
                                Text("DNS upstream: Cloudflare 1.1.1.1 (UDP/53). The VPN service protects its own upstream socket from routing it back into the VPN.", color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, note: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Text(title, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
            Text(value, color = Cyan, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Text(note, color = Muted, fontSize = 9.sp)
        }
    }
}

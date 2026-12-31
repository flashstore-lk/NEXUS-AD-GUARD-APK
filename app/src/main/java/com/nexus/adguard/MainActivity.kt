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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexus.adguard.monitor.NetworkViewModel
import com.nexus.adguard.vpn.AdGuardVpnService
import com.nexus.adguard.vpn.FilterStats
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Night = Color(0xFF050B16)
private val Navy = Color(0xFF0A1729)
private val Glass = Color(0xFF10243B)
private val Glass2 = Color(0xFF142C46)
private val Neon = Color(0xFF55DDF7)
private val Blue = Color(0xFF388BFF)
private val Mint = Color(0xFF54E5B4)
private val Gold = Color(0xFFFFC477)
private val SoftText = Color(0xFF91A9C3)
private val White = Color(0xFFF4FAFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Neon, secondary = Blue, background = Night, surface = Glass,
                onPrimary = Night, onBackground = White, onSurface = White
            )) { NexusApp() }
        }
    }
}

@Composable
private fun NexusApp(vm: NetworkViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(false) }
    var blocked by remember { mutableLongStateOf(0L) }
    var allowed by remember { mutableLongStateOf(0L) }

    fun refreshStats() {
        active = FilterStats.running
        blocked = FilterStats.blocked.get()
        allowed = FilterStats.allowed.get()
    }

    val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            context.startForegroundService(
                Intent(context, AdGuardVpnService::class.java).setAction(AdGuardVpnService.ACTION_START)
            )
        }
    }

    LaunchedEffect(Unit) {
        vm.refresh()
        FilterStats.load(context)
        refreshStats()
        while (true) { delay(900); refreshStats(); vm.refresh() }
    }

    Scaffold(
        containerColor = Night,
        bottomBar = { NexusBottomBar(tab) { tab = it } }
    ) { insets ->
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF102B49), Navy, Night))
        )) {
            Box(
                Modifier.align(Alignment.TopEnd).size(260.dp)
                    .background(Brush.radialGradient(listOf(Color(0x223BCBFF), Color.Transparent)))
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(insets),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { Header() }
                when (tab) {
                    0 -> {
                        item {
                            ProtectionHero(active, blocked, allowed) {
                                if (active) {
                                    context.startService(Intent(context, AdGuardVpnService::class.java)
                                        .setAction(AdGuardVpnService.ACTION_STOP))
                                } else {
                                    val prepare = VpnService.prepare(context)
                                    if (prepare == null) {
                                        context.startForegroundService(Intent(context, AdGuardVpnService::class.java)
                                            .setAction(AdGuardVpnService.ACTION_START))
                                    } else vpnConsent.launch(prepare)
                                }
                            }
                        }
                        item {
                            SectionHeading("LIVE OVERVIEW", "DNS activity counters")
                            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                StatCard("BLOCKED", blocked.toString(), "Filtered domains", Icons.Default.Shield, Mint, Modifier.weight(1f))
                                StatCard("ALLOWED", allowed.toString(), "Passed requests", Icons.Default.CheckCircle, Neon, Modifier.weight(1f))
                            }
                        }
                        item {
                            SectionHeading("YOUR CONNECTION", "Current network")
                            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                SmallInfoCard("NETWORK", state.networkType, Icons.Default.Wifi, Modifier.weight(1f))
                                SmallInfoCard("PROTECTION", if (active) "Running" else "Standby",
                                    Icons.Default.Lock, Modifier.weight(1f), if (active) Mint else Gold)
                            }
                        }
                        item { CoverageCard() }
                    }
                    1 -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            SectionHeading("NETWORK MONITOR", "Connection diagnostics")
                            WideInfoCard("CONNECTED NETWORK", state.networkType, "Active Android network", Icons.Default.Wifi)
                            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                StatCard("LINK DOWN", state.downlinkKbps?.let { "%.1f".format(it / 1000.0) } ?: "—",
                                    "Mbps estimate", Icons.Default.ArrowDownward, Neon, Modifier.weight(1f))
                                StatCard("LINK UP", state.uplinkKbps?.let { "%.1f".format(it / 1000.0) } ?: "—",
                                    "Mbps estimate", Icons.Default.ArrowUpward, Blue, Modifier.weight(1f))
                            }
                            DnsProviderCard()
                            SignalCard(state.signalDbm)
                            LatencyCard(state.latencyText, state.testing, state.error, { vm.runLatencyTest() }, { vm.refresh() })
                        }
                    }
                    2 -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionHeading("SMART FILTERS", "What NEXUS currently checks")
                            FilterRow("Ad & tracker blocking", "DNS domain blocklist", true)
                            FilterRow("Known encrypted-DNS endpoints", "Blocks selected resolver hostnames only; not all DoH / DoT", true)
                            FilterRow("DNS provider profiles", "Auto, Cloudflare or Google; saved per network", true)
                            FilterRow("Large DNS replies", "Retries truncated UDP replies over DNS-over-TCP", true)
                            WideInfoCard("FILTER COUNTERS", "$blocked blocked  •  $allowed allowed",
                                "These count processed DNS requests, not every ad or network packet.", Icons.Default.Analytics)
                            WideInfoCard("COVERAGE LIMITS", "DNS-level protection",
                                "Does not inspect HTTPS content. Same-domain ads, app-bundled ads and some encrypted DNS traffic may not be blocked.",
                                Icons.Default.Info)
                        }
                    }
                    else -> item { ManagementScreen(context) }
                }
                item {
                    Text("NEXUS AD GUARD  •  BUILT FOR PRIVACY", color = SoftText,
                        fontSize = 9.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 5.dp))
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF102943), Color(0x66132640))))
            .border(1.dp, Color(0x334BD7F4), RoundedCornerShape(22.dp)).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(18.dp))
                .background(Brush.radialGradient(listOf(Color(0xFF17466A), Color(0xFF0A1A30))))
                .border(1.dp, Color(0x6655DDF7), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(46.dp)) {
                drawCircle(Color(0x6655DDF7), radius = size.minDimension * 0.43f,
                    style = Stroke(width = 1.4.dp.toPx()))
                drawCircle(Color(0x8855DDF7), radius = size.minDimension * 0.27f,
                    style = Stroke(width = 1.dp.toPx()))
                drawLine(Neon, androidx.compose.ui.geometry.Offset(size.width * .12f, size.height * .5f),
                    androidx.compose.ui.geometry.Offset(size.width * .88f, size.height * .5f), 1.dp.toPx())
                drawLine(Neon, androidx.compose.ui.geometry.Offset(size.width * .5f, size.height * .12f),
                    androidx.compose.ui.geometry.Offset(size.width * .5f, size.height * .88f), 1.dp.toPx())
            }
            Icon(Icons.Default.Bolt, "NEXUS system symbol", tint = Neon, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text("N E X U S", color = Neon, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("AD GUARD", color = White, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 0.4.sp)
            Text("SMART • PRIVATE • SECURE", color = SoftText, fontSize = 9.sp, letterSpacing = 1.sp)
        }
        Icon(Icons.Default.VerifiedUser, null, tint = Neon, modifier = Modifier.size(25.dp))
    }
}

@Composable
private fun ProtectionHero(active: Boolean, blocked: Long, allowed: Long, onToggle: () -> Unit) {
    val infinite = rememberInfiniteTransition(label = "heroGlow")
    val glow = infinite.animateFloat(
        initialValue = 0.35f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "glow"
    )
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0x5545C9F4), RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Glass)
    ) {
        Box(Modifier.fillMaxWidth().background(
            Brush.verticalGradient(listOf(Color(0xFF183B5B), Color(0xFF10243B)))
        )) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("REAL-TIME PROTECTION", color = SoftText, fontSize = 10.sp,
                    letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(13.dp))
                Box(contentAlignment = Alignment.Center) {
                    // glow is read only while drawing, so the card is not recomposed every frame.
                    Canvas(Modifier.size(142.dp)) {
                        drawCircle(Color(0x224BD8F4), style = Stroke(width = 2.dp.toPx()))
                        drawCircle(
                            Brush.sweepGradient(listOf(Neon.copy(alpha = glow.value), Blue, Mint, Neon)),
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Box(
                        Modifier.size(112.dp).clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color(0xFF1D5275), Color(0xFF0A1B30)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Shield, null, tint = if (active) Mint else Neon,
                            modifier = Modifier.size(64.dp).graphicsLayer { alpha = if (active) glow.value else 0.95f })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(if (active) "YOU ARE PROTECTED" else "PROTECTION IS OFF",
                    color = White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (active) "Local DNS filtering is running" else "Turn on DNS filtering to begin",
                    color = if (active) Mint else Gold, fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onToggle,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(17.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (active) Color(0xFF9B4057) else Blue,
                        contentColor = White
                    )
                ) {
                    Icon(if (active) Icons.Default.PowerSettingsNew else Icons.Default.Shield, null)
                    Spacer(Modifier.width(9.dp))
                    Text(if (active) "TURN PROTECTION OFF" else "ACTIVATE PROTECTION",
                        fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                }
                Spacer(Modifier.height(11.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (active) Mint else Gold))
                    Spacer(Modifier.width(7.dp))
                    Text(if (active) "VPN SERVICE CONNECTED" else "WAITING FOR YOUR PERMISSION",
                        color = SoftText, fontSize = 9.sp, letterSpacing = 0.8.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    MiniCount("BLOCKED", blocked, Mint)
                    Box(Modifier.width(1.dp).height(30.dp).background(Color(0x334D7798)))
                    MiniCount("ALLOWED", allowed, Neon)
                }
            }
        }
    }
}

@Composable
private fun MiniCount(label: String, value: Long, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), color = color, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(label, color = SoftText, fontSize = 9.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(Modifier.padding(start = 3.dp, bottom = 1.dp)) {
        Text(title, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Text(subtitle, color = SoftText, fontSize = 10.sp)
    }
}

@Composable
private fun StatCard(title: String, value: String, detail: String,
                     icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Color, modifier: Modifier) {
    Card(
        modifier = modifier.border(1.dp, Color(0x223C9BC0), RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Glass)
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text(title, color = SoftText, fontSize = 9.sp, letterSpacing = 1.sp, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            Text(value, color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = SoftText, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SmallInfoCard(title: String, value: String,
                          icon: androidx.compose.ui.graphics.vector.ImageVector,
                          modifier: Modifier, accent: Color = Neon) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Glass)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, color = SoftText, fontSize = 8.sp, letterSpacing = 1.sp)
                Text(value, color = White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun WideInfoCard(title: String, value: String, detail: String,
                         icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Glass)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(0x223EC9F4)),
                contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Neon)
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = SoftText, fontSize = 9.sp, letterSpacing = 1.1.sp)
                Text(value, color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(detail, color = SoftText, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun CoverageCard() {
    Card(modifier = Modifier.fillMaxWidth().border(1.dp, Color(0x3348C8EB), RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Glass)) {
        Column(Modifier.padding(17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FilterAlt, null, tint = Neon)
                Spacer(Modifier.width(9.dp))
                Text("FILTER ENGINE", color = White, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.weight(1f))
                Surface(color = Color(0x2249DDB2), shape = CircleShape) {
                    Text("BETA", color = Mint, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("UDP DNS filtering • IPv4 / IPv6 parsing • DNS-over-TCP retry",
                color = White, fontSize = 12.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(9.dp))
            Text("DNS filtering cannot remove every ad. Same-domain ads and some encrypted DNS traffic may bypass domain rules.",
                color = Gold, fontSize = 10.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun LatencyCard(value: String, testing: Boolean, error: String?,
                        run: () -> Unit, refresh: () -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Glass)) {
        Column(Modifier.fillMaxWidth().padding(17.dp)) {
            Text("SPEED TEST", color = Neon, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(value, color = White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            if (error != null) Text(error, color = Gold, fontSize = 10.sp)
            Spacer(Modifier.height(12.dp))
            Button(onClick = run, enabled = !testing, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Speed, null); Spacer(Modifier.width(8.dp))
                Text(if (testing) "TESTING…" else "RUN SPEED TEST")
            }
            OutlinedButton(onClick = refresh, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(8.dp)); Text("REFRESH NETWORK")
            }
        }
    }
}

@Composable
private fun FilterRow(title: String, subtitle: String, supported: Boolean) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Glass)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (supported) Icons.Default.CheckCircle else Icons.Default.Schedule,
                null, tint = if (supported) Mint else Gold)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(subtitle, color = SoftText, fontSize = 10.sp)
            }
            Text(if (supported) "ON" else "PENDING",
                color = if (supported) Mint else Gold, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NexusBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val names = listOf("HOME", "NETWORK", "FILTERS", "SETTINGS")
    val icons = listOf(Icons.Default.Shield, Icons.Default.Wifi, Icons.Default.FilterAlt, Icons.Default.Settings)
    NavigationBar(containerColor = Color(0xFF0B1A2D), tonalElevation = 0.dp) {
        names.forEachIndexed { index, name ->
            NavigationBarItem(
                selected = selected == index,
                onClick = { onSelect(index) },
                icon = { Icon(icons[index], contentDescription = name, modifier = Modifier.size(21.dp)) },
                label = { Text(name, fontSize = 8.sp, letterSpacing = 0.6.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Night, selectedTextColor = Neon,
                    indicatorColor = Neon, unselectedIconColor = SoftText,
                    unselectedTextColor = SoftText
                )
            )
        }
    }
}

@Composable
private fun SignalCard(dbm: Int?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    WideInfoCard("SIGNAL STRENGTH", dbm?.let { "$it dBm" } ?: "Not reported by this device",
        "Closer to 0 is better. Move around to find the strongest spot.", Icons.Default.SignalCellularAlt)
    OutlinedButton(onClick = {
        context.startActivity(Intent(android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
    }, modifier = Modifier.fillMaxWidth()) { Text("SWITCH NETWORK") }
}


@Composable
private fun ManagementScreen(context: android.content.Context) {
    var whiteInput by remember { mutableStateOf("") }
    var blockInput by remember { mutableStateOf("") }
    var whitelist by remember { mutableStateOf(RulesStore.whitelist(context).toList().sorted()) }
    var custom by remember { mutableStateOf(RulesStore.customBlocked(context).toList().sorted()) }
    var logs by remember { mutableStateOf(RulesStore.logs(context)) }
    var updateMessage by remember { mutableStateOf("Checking blocklist status…") }
    var updating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun reload() {
        whitelist = RulesStore.whitelist(context).toList().sorted()
        custom = RulesStore.customBlocked(context).toList().sorted()
        logs = RulesStore.logs(context)

        context.startService(
            Intent(context, AdGuardVpnService::class.java)
                .setAction(AdGuardVpnService.ACTION_RELOAD_RULES)
        )
    }
    fun updateList() {
        if (updating) return
        updating = true
        updateMessage = "Updating community blocklist…"
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val result = RulesStore.updateBlocklist(context)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                updateMessage = result.fold({ "Updated: ${it} domains" }, { "Update failed: ${it.message ?: "network error"}" })
                if (result.isSuccess) reload()
                updating = false
            }
        }
    }
    LaunchedEffect(Unit) {
        if (RulesStore.shouldAutoUpdate(context)) updateList()
        else updateMessage = "Blocklist is up to date (24-hour check)"
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionHeading("SMART RULES", "Whitelist & custom blocklist")
        WideInfoCard("WHITELIST", "Always allow selected domains",
            "Whitelist rules override built-in, downloaded and custom block rules.", Icons.Default.VerifiedUser)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = whiteInput, onValueChange = { whiteInput = it },
                modifier = Modifier.weight(1f), singleLine = true, label = { Text("example.com") })
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                RulesStore.addWhitelist(context, whiteInput)
                whiteInput = ""; reload()
            }, enabled = whiteInput.isNotBlank()) { Text("ADD") }
        }
        whitelist.forEach { domain ->
            RuleLine(domain) { RulesStore.removeWhitelist(context, domain); reload() }
        }

        Divider(color = SoftText.copy(alpha = .25f))
        WideInfoCard("CUSTOM BLOCKLIST", "Block your own domains",
            "Domains and their subdomains will be blocked while protection is running.", Icons.Default.Block)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = blockInput, onValueChange = { blockInput = it },
                modifier = Modifier.weight(1f), singleLine = true, label = { Text("ads.example.com") })
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                RulesStore.addCustomBlocked(context, blockInput)
                blockInput = ""; reload()
            }, enabled = blockInput.isNotBlank()) { Text("ADD") }
        }
        custom.forEach { domain ->
            RuleLine(domain) { RulesStore.removeCustomBlocked(context, domain); reload() }
        }

        Divider(color = SoftText.copy(alpha = .25f))
        SectionHeading("AUTO UPDATE", "Community DNS blocklist")
        WideInfoCard("REMOTE LIST", "StevenBlack hosts",
            "Checks for updates when this screen opens, at most once every 24 hours. Manual update is also available.", Icons.Default.CloudSync)
        Text(updateMessage, color = SoftText, fontSize = 12.sp)
        Button(onClick = { updateList() }, enabled = !updating, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Sync, null); Spacer(Modifier.width(8.dp))
            Text(if (updating) "UPDATING…" else "UPDATE BLOCKLIST NOW")
        }

        Divider(color = SoftText.copy(alpha = .25f))
        SectionHeading("BLOCKED DOMAINS", "Latest 200 blocked DNS requests")
        if (logs.isEmpty()) Text("No blocked domains recorded yet.", color = SoftText)
        logs.take(30).forEach { entry ->
            val domain = entry.substringAfter('|', entry)
            val time = entry.substringBefore('|').toLongOrNull()
            val stamp = time?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "Recorded"
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Glass).padding(12.dp)) {
                Text(domain, color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(stamp, color = SoftText, fontSize = 10.sp)
            }
        }
        OutlinedButton(onClick = { RulesStore.clearLogs(context); reload() },
            modifier = Modifier.fillMaxWidth()) { Text("CLEAR BLOCK LOG") }
    }
}

@Composable
private fun RuleLine(domain: String, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Glass).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(domain, modifier = Modifier.weight(1f), color = White, fontSize = 12.sp)
        IconButton(onClick = onRemove) { Icon(Icons.Default.Close, "Remove", tint = Gold) }
    }
}

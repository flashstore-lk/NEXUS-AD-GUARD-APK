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
        while (true) {
            delay(1800)
            refreshStats()
        }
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
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tab) {
                    0 -> {
                        item {
                            ConnectionSummaryCard(
                                network = state.networkType,
                                protected = active,
                                dns = "Cloudflare DNS",
                                address = "1.1.1.1 • DNS over UDP"
                            )
                        }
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
                            SectionHeading("LIVE OVERVIEW", "Processed DNS requests")
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                StatCard("BLOCKED", blocked.toString(), "Filtered", Icons.Default.Shield, Mint, Modifier.weight(1f))
                                StatCard("ALLOWED", allowed.toString(), "Passed", Icons.Default.CheckCircle, Neon, Modifier.weight(1f))
                            }
                        }
                        item { ExpandablePanel("PROTECTION DETAILS", "DNS filtering coverage", Icons.Default.Info) { CoverageCard() } }
                    }
                    1 -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeading("CONNECTION", "Live network overview")
                            ConnectionSummaryCard(state.networkType, active, "Cloudflare DNS", "1.1.1.1 • DNS over UDP")
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                StatCard("DOWNLOAD", state.downlinkKbps?.let { "%.1f".format(it / 1000.0) } ?: "—",
                                    "Mbps estimate", Icons.Default.ArrowDownward, Neon, Modifier.weight(1f))
                                StatCard("UPLOAD", state.uplinkKbps?.let { "%.1f".format(it / 1000.0) } ?: "—",
                                    "Mbps estimate", Icons.Default.ArrowUpward, Blue, Modifier.weight(1f))
                            }
                            ExpandablePanel("NETWORK DIAGNOSTICS", "Signal and speed test", Icons.Default.Tune) {
                                SignalCard(state.signalDbm)
                                LatencyCard(state.latencyText, state.testing, state.error, { vm.runLatencyTest() }, { vm.refresh() })
                            }
                        }
                    }
                    2 -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeading("SMART FILTERS", "Protection modules")
                            WideInfoCard("AD & TRACKER BLOCKING", "DNS domain blocklist",
                                "Known advertising and tracking domains", Icons.Default.Shield)
                            WideInfoCard("FILTER COUNTERS", "$blocked blocked  •  $allowed allowed",
                                "Processed DNS requests", Icons.Default.Analytics)
                            ExpandablePanel("FILTER MODULES", "Resolver rules and DNS handling", Icons.Default.FilterAlt) {
                                FilterRow("Known encrypted-DNS endpoints", "Selected resolver hostnames only; not all DoH / DoT", true)
                                FilterRow("DNS provider profiles", "Auto, Cloudflare or Google; saved per network", true)
                                FilterRow("Large DNS replies", "Retries truncated UDP replies over DNS-over-TCP", true)
                            }
                            ExpandablePanel("COVERAGE LIMITS", "What DNS filtering can and cannot block", Icons.Default.Info) {
                                WideInfoCard("DNS-LEVEL PROTECTION", "Not HTTPS inspection",
                                    "Same-domain ads, app-bundled ads and some encrypted DNS traffic may not be blocked.",
                                    Icons.Default.Info)
                            }
                        }
                    }
                    else -> item { ManagementScreen(context) }
                }
                item { Spacer(Modifier.height(2.dp)) }
            }
        }
    }
}

@Composable
private fun ProtectionHero(active: Boolean, blocked: Long, allowed: Long, onToggle: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0x6646CFF2), RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Glass)
    ) {
        Box(
            Modifier.fillMaxWidth().background(
                Brush.verticalGradient(listOf(Color(0xFF173B59), Color(0xFF0D2036)))
            )
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("REAL-TIME PROTECTION", color = SoftText, fontSize = 9.sp,
                    letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(9.dp))
                Box(
                    Modifier.size(104.dp).border(
                        width = 4.dp,
                        brush = Brush.sweepGradient(listOf(Mint, Neon, Blue, Mint)),
                        shape = CircleShape
                    ).padding(8.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF1D5275), Color(0xFF08182B)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Shield, null, tint = if (active) Mint else Neon,
                        modifier = Modifier.size(53.dp))
                }
                Spacer(Modifier.height(9.dp))
                Text(if (active) "YOU ARE PROTECTED" else "PROTECTION IS OFF",
                    color = White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (active) "Local DNS filtering is running" else "Turn on DNS filtering to begin",
                    color = if (active) Mint else Gold, fontSize = 11.sp)
                Spacer(Modifier.height(13.dp))
                Button(
                    onClick = onToggle,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (active) Color(0xFF9B4057) else Blue,
                        contentColor = White
                    )
                ) {
                    Icon(if (active) Icons.Default.PowerSettingsNew else Icons.Default.Shield, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (active) "TURN PROTECTION OFF" else "ACTIVATE PROTECTION",
                        fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (active) Mint else Gold))
                    Spacer(Modifier.width(6.dp))
                    Text(if (active) "VPN SERVICE CONNECTED" else "WAITING FOR PERMISSION",
                        color = SoftText, fontSize = 8.sp, letterSpacing = 0.7.sp)
                }
                Spacer(Modifier.height(11.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    MiniCount("BLOCKED", blocked, Mint)
                    Box(Modifier.width(1.dp).height(26.dp).background(Color(0x334D7798)))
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
private fun ConnectionSummaryCard(network: String, protected: Boolean, dns: String, address: String) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0x5547CBEF), RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Glass2)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(37.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0x224BDCF5)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Wifi, null, tint = Neon, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("YOUR CONNECTION", color = SoftText, fontSize = 8.sp, letterSpacing = 1.2.sp)
                    Text(network, color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Surface(
                    color = if (protected) Color(0x2249DDB2) else Color(0x22FFC477),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(if (protected) "SECURE" else "STANDBY",
                        color = if (protected) Mint else Gold,
                        fontSize = 8.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                }
            }
            Spacer(Modifier.height(9.dp))
            HorizontalDivider(color = Color(0x2249B9D7))
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Dns, null, tint = Neon, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(dns, color = White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(address, color = SoftText, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun ExpandablePanel(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0x223FC3E8), RoundedCornerShape(17.dp)),
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Glass)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expanded = !expanded },
                color = Color.Transparent,
                shape = RoundedCornerShape(17.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, null, tint = Neon, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = .5.sp)
                        Text(subtitle, color = SoftText, fontSize = 9.sp)
                    }
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand", tint = Neon)
                }
            }
            if (expanded) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    content = content
                )
            }
        }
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
        Column(Modifier.fillMaxWidth().padding(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text(title, color = SoftText, fontSize = 9.sp, letterSpacing = 1.sp, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            Text(value, color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeading("SMART RULES", "Manage allow and block domains")

        ExpandablePanel("WHITELIST", "${whitelist.size} allowed domains", Icons.Default.VerifiedUser) {
            Text("Whitelist rules override built-in, downloaded and custom block rules.",
                color = SoftText, fontSize = 10.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = whiteInput, onValueChange = { whiteInput = it },
                    modifier = Modifier.weight(1f), singleLine = true, label = { Text("example.com") })
                Spacer(Modifier.width(7.dp))
                Button(onClick = {
                    RulesStore.addWhitelist(context, whiteInput.trim())
                    whiteInput = ""; reload()
                }, enabled = whiteInput.isNotBlank()) { Text("ADD") }
            }
            whitelist.forEach { domain ->
                RuleLine(domain) { RulesStore.removeWhitelist(context, domain); reload() }
            }
        }

        ExpandablePanel("CUSTOM BLOCKLIST", "${custom.size} custom domains", Icons.Default.Block) {
            Text("Domains and their subdomains are blocked while protection is running.",
                color = SoftText, fontSize = 10.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = blockInput, onValueChange = { blockInput = it },
                    modifier = Modifier.weight(1f), singleLine = true, label = { Text("ads.example.com") })
                Spacer(Modifier.width(7.dp))
                Button(onClick = {
                    RulesStore.addCustomBlocked(context, blockInput.trim())
                    blockInput = ""; reload()
                }, enabled = blockInput.isNotBlank()) { Text("ADD") }
            }
            custom.forEach { domain ->
                RuleLine(domain) { RulesStore.removeCustomBlocked(context, domain); reload() }
            }
        }

        ExpandablePanel("AUTO UPDATE", "Community DNS blocklist", Icons.Default.CloudSync) {
            WideInfoCard("REMOTE LIST", "StevenBlack hosts",
                "Checks when this screen opens, at most once every 24 hours. Manual update is available.",
                Icons.Default.CloudSync)
            Text(updateMessage, color = SoftText, fontSize = 11.sp)
            Button(onClick = { updateList() }, enabled = !updating, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Sync, null); Spacer(Modifier.width(8.dp))
                Text(if (updating) "UPDATING…" else "UPDATE BLOCKLIST NOW")
            }
        }

        ExpandablePanel("BLOCKED DOMAINS", "Latest ${logs.size.coerceAtMost(200)} blocked DNS requests", Icons.Default.History) {
            if (logs.isEmpty()) Text("No blocked domains recorded yet.", color = SoftText)
            logs.take(30).forEach { entry ->
                val domain = entry.substringAfter('|', entry)
                val time = entry.substringBefore('|').toLongOrNull()
                val stamp = time?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "Recorded"
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(Glass2).padding(10.dp)) {
                    Text(domain, color = White, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                    Text(stamp, color = SoftText, fontSize = 9.sp)
                }
            }
            OutlinedButton(onClick = { RulesStore.clearLogs(context); reload() },
                modifier = Modifier.fillMaxWidth()) { Text("CLEAR BLOCK LOG") }
        }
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

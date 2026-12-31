package com.nexus.adguard.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.nexus.adguard.RulesStore
import com.nexus.adguard.engine.DomainFilter
import com.nexus.adguard.engine.DnsWire
import com.nexus.adguard.engine.UdpDnsPacket
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class AdGuardVpnService : VpnService() {
    @Volatile private var tunnel: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    @Volatile private var worker: Thread? = null
    @Volatile private var blockedCount = 0L
    @Volatile private var passedCount = 0L

    private data class RuleSnapshot(
        val blocked: DomainFilter,
        val allowed: DomainFilter
    )

    @Volatile
    private var ruleSnapshot = RuleSnapshot(
        DomainFilter(emptySet()),
        DomainFilter(emptySet())
    )

    @Synchronized
    private fun reloadRules() {
        val baseRules = try {
            assets.open("hosts.txt").bufferedReader().useLines { it.toList() }
        } catch (_: Exception) {
            emptyList()
        }

        val blocked = baseRules +
            RulesStore.remoteBlocked(this).toList() +
            RulesStore.customBlocked(this).toList()

        val allowed = RulesStore.whitelist(this).toList()

        ruleSnapshot = RuleSnapshot(
            DomainFilter.fromLines(blocked),
            DomainFilter.fromLines(allowed)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopFiltering()
            ACTION_START -> startFiltering()
            ACTION_RELOAD_RULES -> {
                if (running.get()) {
                    thread(name = "NexusRulesReload", isDaemon = true) {
                        if (running.get()) reloadRules()
                    }
                } else {
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun saveStats(isRunning: Boolean) {
        FilterStats.update(isRunning, blockedCount, passedCount)

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean("running", isRunning)
            .putLong("blocked", blockedCount)
            .putLong("allowed", passedCount)
            .apply()
    }

    private fun startFiltering() {
        if (running.get()) return
        val saved = getSharedPreferences(PREFS, MODE_PRIVATE)
        blockedCount = saved.getLong("blocked", 0L)
        passedCount = saved.getLong("allowed", 0L)
        startForeground(NOTIFICATION_ID, notification("Starting local DNS filter"))
        try {
            val established = Builder().setSession("NEXUS AD GUARD").setMtu(1500)
                .addAddress("10.111.0.1", 32).addDnsServer("10.111.0.2").addRoute("10.111.0.2", 32)
                .addAddress("fd42:1111:2222::1", 128).addDnsServer("fd42:1111:2222::2")
                .addRoute("fd42:1111:2222::2", 128).establish()
            if (established == null) {
                saveStats(false); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return
            }
            tunnel = established
            running.set(true)
            saveStats(true)
            worker = thread(name = "NexusDnsTunnel", isDaemon = true) { packetLoop(established) }
        } catch (_: Exception) {
            running.set(false); saveStats(false)
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        }
    }

    private fun packetLoop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(32767)
        reloadRules()
        while (running.get()) {
            try {
                val count = input.read(buffer)
                if (count <= 0) continue
                val parsed = UdpDnsPacket.parse(buffer, count) ?: continue
                val query = DnsWire.readQuery(parsed.dns) ?: continue
                val currentRules = ruleSnapshot
                val response = if (currentRules.blocked.isBlocked(query.name) &&
                    !currentRules.allowed.isBlocked(query.name)) {
                    blockedCount++; RulesStore.recordBlocked(this, query.name); saveStats(true); DnsWire.nxdomain(parsed.dns)
                } else {
                    val forwarded = forwardDns(parsed.dns) ?: continue
                    passedCount++; saveStats(true); forwarded
                }
                output.write(UdpDnsPacket.buildResponse(parsed, response))
            } catch (_: Exception) {
                if (running.get()) continue else break
            }
        }
        try { input.close() } catch (_: Exception) {}
    }

    private fun forwardDns(query: ByteArray): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            if (!protect(socket)) return null
            socket.soTimeout = 4500
            val address = InetAddress.getByName("1.1.1.1")
            socket.send(DatagramPacket(query, query.size, address, 53))
            val data = ByteArray(4096)
            val packet = DatagramPacket(data, data.size)
            socket.receive(packet)
            packet.data.copyOf(packet.length).takeIf { DnsWire.isResponseTo(query, it) }
        } catch (_: Exception) { null } finally { socket?.close() }
    }

    private fun stopFiltering() {
        running.set(false)
        try { tunnel?.close() } catch (_: Exception) {}
        tunnel = null; worker?.interrupt(); worker = null
        saveStats(false)
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    private fun notification(message: String): Notification {
        val channel = "nexus_dns_filter"
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "NEXUS DNS protection", NotificationManager.IMPORTANCE_LOW))
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channel)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setContentTitle("NEXUS AD GUARD").setContentText(message)
            .setSmallIcon(android.R.drawable.ic_lock_lock).setOngoing(true).build()
    }

    override fun onRevoke() { stopFiltering(); super.onRevoke() }

    override fun onDestroy() {
        running.set(false)
        try { tunnel?.close() } catch (_: Exception) {}
        tunnel = null; saveStats(false)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.nexus.adguard.action.START"
        const val ACTION_STOP = "com.nexus.adguard.action.STOP"
        const val ACTION_RELOAD_RULES = "com.nexus.adguard.action.RELOAD_RULES"
        private const val NOTIFICATION_ID = 101
        private const val PREFS = "nexus_filter_stats"
    }
}

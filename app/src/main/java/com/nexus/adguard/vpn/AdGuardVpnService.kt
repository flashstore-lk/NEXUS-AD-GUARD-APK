package com.nexus.adguard.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor

/**
 * Safe VPN integration scaffold. This milestone deliberately does not establish
 * a TUN interface or claim to filter traffic. A production DNS-only VPN needs
 * packet parsing, DNS forwarding, encrypted upstream transport, IPv4/IPv6,
 * TCP fallback, checksums, lifecycle recovery and extensive device testing.
 */
class AdGuardVpnService : VpnService() {
    private var tunnel: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        if (intent?.action == ACTION_START) {
            startForeground(NOTIFICATION_ID, buildNotification())
            // Intentionally not calling Builder.establish() until packet engine is complete.
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val channelId = "nexus_protection"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "NEXUS protection", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("NEXUS AD GUARD")
                .setContentText("VPN engine integration is not active in this build")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("NEXUS AD GUARD")
                .setContentText("VPN engine integration is not active in this build")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build()
        }
    }

    override fun onDestroy() {
        tunnel?.close()
        tunnel = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.nexus.adguard.action.START"
        const val ACTION_STOP = "com.nexus.adguard.action.STOP"
        private const val NOTIFICATION_ID = 101
    }
}

package com.nexus.adguard.vpn

import android.content.Context
import java.util.concurrent.atomic.AtomicLong

object FilterStats {
    @Volatile
    var running: Boolean = false
        private set

    val blocked = AtomicLong(0L)
    val allowed = AtomicLong(0L)

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(
            "nexus_filter_stats",
            Context.MODE_PRIVATE
        )
        running = prefs.getBoolean("running", false)
        blocked.set(prefs.getLong("blocked", 0L))
        allowed.set(prefs.getLong("allowed", 0L))
    }

    internal fun update(
        isRunning: Boolean,
        blockedCount: Long,
        allowedCount: Long
    ) {
        running = isRunning
        blocked.set(blockedCount)
        allowed.set(allowedCount)
    }

    fun reset(context: Context) {
        blocked.set(0L)
        allowed.set(0L)

        context.getSharedPreferences(
            "nexus_filter_stats",
            Context.MODE_PRIVATE
        ).edit()
            .putLong("blocked", 0L)
            .putLong("allowed", 0L)
            .apply()
    }
}

package com.nexus.adguard

import android.content.Context
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

object RulesStore {
    private const val PREFS = "nexus_filter_rules"
    private const val KEY_WHITE = "whitelist"
    private const val KEY_CUSTOM = "custom_blocklist"
    private const val KEY_LOGS = "blocked_logs"
    private const val KEY_UPDATE = "last_update"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun whitelist(context: Context): Set<String> = prefs(context).getStringSet(KEY_WHITE, emptySet())?.toSet() ?: emptySet()
    fun customBlocked(context: Context): Set<String> = prefs(context).getStringSet(KEY_CUSTOM, emptySet())?.toSet() ?: emptySet()

    fun addWhitelist(context: Context, domain: String) = add(context, KEY_WHITE, domain)
    fun removeWhitelist(context: Context, domain: String) = remove(context, KEY_WHITE, domain)
    fun addCustomBlocked(context: Context, domain: String) = add(context, KEY_CUSTOM, domain)
    fun removeCustomBlocked(context: Context, domain: String) = remove(context, KEY_CUSTOM, domain)

    private fun clean(value: String): String? {
        val d = value.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/').trimEnd('.')
        return d.takeIf { it.length in 1..253 && it.contains('.') && d.none { c -> c.isWhitespace() || c == ':' || c == '*' } }
    }
    private fun add(context: Context, key: String, raw: String) {
        val d = clean(raw) ?: return
        val values = prefs(context).getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        values.add(d); prefs(context).edit().putStringSet(key, values).apply()
    }
    private fun remove(context: Context, key: String, raw: String) {
        val d = clean(raw) ?: return
        val values = prefs(context).getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        values.remove(d); prefs(context).edit().putStringSet(key, values).apply()
    }

    fun recordBlocked(context: Context, domain: String) {
        val p = prefs(context)
        val arr = try { JSONArray(p.getString(KEY_LOGS, "[]")) } catch (_: Exception) { JSONArray() }
        arr.put(System.currentTimeMillis().toString() + "|" + domain)
        val trimmed = JSONArray()
        for (i in maxOf(0, arr.length() - 200) until arr.length()) trimmed.put(arr.getString(i))
        p.edit().putString(KEY_LOGS, trimmed.toString()).apply()
    }
    fun logs(context: Context): List<String> {
        val arr = try { JSONArray(prefs(context).getString(KEY_LOGS, "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until arr.length()).mapNotNull { try { arr.getString(it) } catch (_: Exception) { null } }.reversed()
    }
    fun clearLogs(context: Context) { prefs(context).edit().putString(KEY_LOGS, "[]").apply() }

    /** Downloads and stores a hosts-format list; call from a background thread. */
    fun updateBlocklist(context: Context): Result<Int> = runCatching {
        val url = URL("https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000; readTimeout = 20000; requestMethod = "GET"
            setRequestProperty("User-Agent", "NEXUS-AD-GUARD")
        }
        try {
            val domains = connection.inputStream.bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val parts = line.substringBefore('#').trim().split(Regex("\\s+"))
                    if (parts.size >= 2 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1" || parts[0] == "::")) clean(parts[1]) else null
                }.filter { it != null && it != "localhost" && it != "local" }.toSet()
            }
            require(domains.isNotEmpty()) { "Downloaded list was empty" }
            prefs(context).edit().putStringSet("remote_blocklist", domains).putLong(KEY_UPDATE, System.currentTimeMillis()).apply()
            domains.size
        } finally { connection.disconnect() }
    }
    fun remoteBlocked(context: Context): Set<String> = prefs(context).getStringSet("remote_blocklist", emptySet())?.toSet() ?: emptySet()
    fun shouldAutoUpdate(context: Context): Boolean = System.currentTimeMillis() - prefs(context).getLong(KEY_UPDATE, 0L) > 24L * 60 * 60 * 1000
    fun lastUpdate(context: Context): Long = prefs(context).getLong(KEY_UPDATE, 0L)
}

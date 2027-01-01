
package com.nexus.adguard

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption

enum class HaGeZiProfile(
    val title: String,
    val url: String
) {
    LIGHT(
        "LIGHT",
        "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/wildcard/light-onlydomains.txt"
    ),
    NORMAL(
        "NORMAL",
        "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/wildcard/multi-onlydomains.txt"
    ),
    PRO_MINI(
        "PRO MINI",
        "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/wildcard/pro.mini-onlydomains.txt"
    )
}

object RulesStore {

    private const val PREFS = "nexus_filter_rules"
    private const val KEY_WHITE = "whitelist"
    private const val KEY_CUSTOM = "custom_blocklist"
    private const val KEY_LOGS = "blocked_logs"
    private const val KEY_UPDATE = "last_update"

    private const val KEY_HAGEZI_PROFILE = "hagezi_profile"
    private const val KEY_HAGEZI_UPDATE = "hagezi_last_update"

    private const val HAGEZI_FILE = "hagezi-domains.txt"
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private val domainRegex = Regex(
        "(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}"
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun hageziFile(context: Context) =
        File(context.filesDir, HAGEZI_FILE)

    private fun clean(value: String): String? {
        val domain = value.trim()
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .trimEnd('.')

        if (domain.length !in 1..253) return null
        if (!domain.matches(domainRegex)) return null

        return domain
    }

    fun whitelist(context: Context): Set<String> =
        prefs(context)
            .getStringSet(KEY_WHITE, emptySet())
            ?.toSet() ?: emptySet()

    fun customBlocked(context: Context): Set<String> =
        prefs(context)
            .getStringSet(KEY_CUSTOM, emptySet())
            ?.toSet() ?: emptySet()

    fun addWhitelist(context: Context, domain: String) =
        add(context, KEY_WHITE, domain)

    fun removeWhitelist(context: Context, domain: String) =
        remove(context, KEY_WHITE, domain)

    fun addCustomBlocked(context: Context, domain: String) =
        add(context, KEY_CUSTOM, domain)

    fun removeCustomBlocked(context: Context, domain: String) =
        remove(context, KEY_CUSTOM, domain)

    private fun add(
        context: Context,
        key: String,
        raw: String
    ) {
        val domain = clean(raw) ?: return

        val values = prefs(context)
            .getStringSet(key, emptySet())
            ?.toMutableSet() ?: mutableSetOf()

        values.add(domain)

        prefs(context).edit()
            .putStringSet(key, values)
            .apply()
    }

    private fun remove(
        context: Context,
        key: String,
        raw: String
    ) {
        val domain = clean(raw) ?: return

        val values = prefs(context)
            .getStringSet(key, emptySet())
            ?.toMutableSet() ?: mutableSetOf()

        values.remove(domain)

        prefs(context).edit()
            .putStringSet(key, values)
            .apply()
    }

    fun recordBlocked(context: Context, domain: String) {
        val p = prefs(context)

        val arr = try {
            JSONArray(p.getString(KEY_LOGS, "[]"))
        } catch (_: Exception) {
            JSONArray()
        }

        arr.put("${System.currentTimeMillis()}|$domain")

        val trimmed = JSONArray()

        for (i in maxOf(0, arr.length() - 200) until arr.length()) {
            trimmed.put(arr.getString(i))
        }

        p.edit()
            .putString(KEY_LOGS, trimmed.toString())
            .apply()
    }

    fun logs(context: Context): List<String> {
        val arr = try {
            JSONArray(prefs(context).getString(KEY_LOGS, "[]"))
        } catch (_: Exception) {
            JSONArray()
        }

        return (0 until arr.length())
            .mapNotNull {
                try {
                    arr.getString(it)
                } catch (_: Exception) {
                    null
                }
            }
            .reversed()
    }

    fun clearLogs(context: Context) {
        prefs(context).edit()
            .putString(KEY_LOGS, "[]")
            .apply()
    }

    fun selectedHaGeZiProfile(
        context: Context
    ): HaGeZiProfile {
        val saved = prefs(context)
            .getString(KEY_HAGEZI_PROFILE, "LIGHT")

        return HaGeZiProfile.entries
            .firstOrNull { it.name == saved }
            ?: HaGeZiProfile.LIGHT
    }

    fun haGeZiLastUpdate(context: Context): Long =
        prefs(context).getLong(KEY_HAGEZI_UPDATE, 0L)

    fun shouldUpdateHaGeZi(context: Context): Boolean {
        val file = hageziFile(context)

        return !file.exists() ||
            file.length() <= 0L ||
            System.currentTimeMillis() -
                haGeZiLastUpdate(context) > DAY_MS
    }

    fun updateHaGeZi(
        context: Context,
        profile: HaGeZiProfile
    ): Result<Int> = runCatching {

        val connection =
            URL(profile.url).openConnection() as HttpURLConnection

        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.requestMethod = "GET"
        connection.setRequestProperty(
            "User-Agent",
            "NEXUS-AD-GUARD/3.3.1"
        )

        val domains = try {
            require(
                connection.responseCode ==
                    HttpURLConnection.HTTP_OK
            ) {
                "Server returned HTTP ${connection.responseCode}"
            }

            connection.inputStream.bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val value = line
                        .substringBefore('#')
                        .trim()
                        .lowercase()

                    val domain = clean(value) ?: return@mapNotNull null

                    if (domain != "localhost" &&
                        domain != "local"
                    ) domain else null
                }.toHashSet()
            }
        } finally {
            connection.disconnect()
        }

        require(domains.size >= 10000) {
            "Downloaded list failed validation (${domains.size} domains)"
        }

        val target = hageziFile(context)
        val temp = File(
            context.filesDir,
            "$HAGEZI_FILE.tmp"
        )

        try {
            temp.bufferedWriter().use { writer ->
                domains.forEach { domain ->
                    writer.append(domain)
                    writer.newLine()
                }
            }

            require(temp.exists() && temp.length() > 0L) {
                "Temporary list is empty"
            }

            try {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: Exception) {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }

            prefs(context).edit()
                .putString(KEY_HAGEZI_PROFILE, profile.name)
                .putLong(
                    KEY_HAGEZI_UPDATE,
                    System.currentTimeMillis()
                )
                .apply()

            domains.size
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    fun activeRemoteBlocked(context: Context): Set<String> {
        val file = hageziFile(context)

        if (file.exists() && file.length() > 0L) {
            return try {
                file.bufferedReader().useLines { lines ->
                    lines.filter { it.isNotBlank() }.toSet()
                }
            } catch (_: Exception) {
                remoteBlocked(context)
            }
        }

        return remoteBlocked(context)
    }

    fun updateBlocklist(context: Context): Result<Int> =
        runCatching {
            val url = URL(
                "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
            )

            val connection =
                url.openConnection() as HttpURLConnection

            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            connection.requestMethod = "GET"
            connection.setRequestProperty(
                "User-Agent",
                "NEXUS-AD-GUARD/3.3.1"
            )

            try {
                require(
                    connection.responseCode ==
                        HttpURLConnection.HTTP_OK
                ) {
                    "Server returned HTTP ${connection.responseCode}"
                }

                val domains =
                    connection.inputStream.bufferedReader()
                        .useLines { lines ->
                            lines.mapNotNull { line ->
                                val parts = line
                                    .substringBefore('#')
                                    .trim()
                                    .split(Regex("\\s+"))

                                if (
                                    parts.size >= 2 &&
                                    (
                                        parts[0] == "0.0.0.0" ||
                                        parts[0] == "127.0.0.1" ||
                                        parts[0] == "::"
                                    )
                                ) {
                                    clean(parts[1])
                                } else {
                                    null
                                }
                            }.filterNotNull()
                                .filter {
                                    it != "localhost" &&
                                        it != "local"
                                }
                                .toSet()
                        }

                require(domains.size >= 1000) {
                    "Downloaded list failed validation"
                }

                prefs(context).edit()
                    .putStringSet("remote_blocklist", domains)
                    .putLong(
                        KEY_UPDATE,
                        System.currentTimeMillis()
                    )
                    .apply()

                domains.size
            } finally {
                connection.disconnect()
            }
        }

    fun remoteBlocked(context: Context): Set<String> =
        prefs(context)
            .getStringSet("remote_blocklist", emptySet())
            ?.toSet() ?: emptySet()

    fun shouldAutoUpdate(context: Context): Boolean =
        System.currentTimeMillis() -
            prefs(context).getLong(KEY_UPDATE, 0L) > DAY_MS

    fun lastUpdate(context: Context): Long =
        prefs(context).getLong(KEY_UPDATE, 0L)
}

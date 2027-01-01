
package com.nexus.adguard.engine

/**
 * Exact-domain and subdomain matching with suffix hash lookups.
 */
class DomainFilter(blockedDomains: Set<String>) {

    private val rules = blockedDomains.asSequence()
        .map {
            it.substringBefore('#')
                .trim()
                .trimEnd('.')
                .lowercase()
        }
        .filter {
            it.isNotEmpty() &&
                it.contains('.') &&
                !it.startsWith('.') &&
                !it.contains('/')
        }
        .toHashSet()

    fun isBlocked(host: String): Boolean {
        var candidate = host.trim()
            .trimEnd('.')
            .lowercase()

        if (candidate.isEmpty() || candidate.length > 253) {
            return false
        }

        while (true) {
            if (candidate in rules) return true

            val dot = candidate.indexOf('.')

            if (dot < 0) return false

            candidate = candidate.substring(dot + 1)
        }
    }

    fun ruleCount(): Int = rules.size

    companion object {
        fun fromLines(lines: Iterable<String>): DomainFilter {
            return DomainFilter(lines.toSet())
        }
    }
}

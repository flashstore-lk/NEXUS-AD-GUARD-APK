package com.nexus.adguard.engine

/** Exact-domain/subdomain matcher; not yet connected to live DNS traffic. */
class DomainFilter(blockedDomains: Set<String>) {
    private val rules = blockedDomains.map { it.trim().trimEnd('.').lowercase() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()

    fun isBlocked(host: String): Boolean {
        val domain = host.trim().trimEnd('.').lowercase()
        return domain.isNotEmpty() && rules.any { domain == it || domain.endsWith(".$it") }
    }
}

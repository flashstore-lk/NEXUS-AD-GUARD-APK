package com.nexus.adguard.engine

class DomainFilter(blockedDomains: Set<String>) {
    private val rules = blockedDomains.asSequence()
        .map { it.substringBefore('#').trim().trimEnd('.').lowercase() }
        .filter { it.isNotEmpty() && it.contains('.') && !it.startsWith('.') }
        .toSet()

    fun isBlocked(host: String): Boolean {
        val domain = host.trim().trimEnd('.').lowercase()
        return domain.isNotEmpty() && rules.any { domain == it || domain.endsWith(".$it") }
    }

    fun ruleCount(): Int = rules.size

    companion object {
        fun fromLines(lines: List<String>) = DomainFilter(lines.toSet())
    }
}

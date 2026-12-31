package com.nexus.adguard.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainFilterTest {
    private val filter = DomainFilter(setOf("ads.example", "tracker.test"))
    @Test fun exactDomainMatches() = assertTrue(filter.isBlocked("ads.example"))
    @Test fun subdomainMatches() = assertTrue(filter.isBlocked("img.ads.example"))
    @Test fun lookalikesDoNotMatch() {
        assertFalse(filter.isBlocked("notads.example"))
        assertFalse(filter.isBlocked("ads.example.evil"))
    }
}

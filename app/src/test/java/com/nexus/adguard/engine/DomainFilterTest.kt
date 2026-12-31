package com.nexus.adguard.engine

import org.junit.Assert.*
import org.junit.Test

class DomainFilterTest {
    @Test fun exactAndSubdomainMatch() {
        val f = DomainFilter(setOf("ads.example.com"))
        assertTrue(f.isBlocked("ads.example.com"))
        assertTrue(f.isBlocked("img.ads.example.com"))
        assertFalse(f.isBlocked("example.com"))
        assertFalse(f.isBlocked("notads.example.com"))
    }
    @Test fun normalizesAndIgnoresComments() {
        val f = DomainFilter(setOf("Ads.Example.com.", "# comment", "track.test # inline"))
        assertTrue(f.isBlocked("ADS.EXAMPLE.COM."))
        assertTrue(f.isBlocked("track.test"))
        assertEquals(2, f.ruleCount())
    }
}

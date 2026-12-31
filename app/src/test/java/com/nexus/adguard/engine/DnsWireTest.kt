package com.nexus.adguard.engine

import org.junit.Assert.*
import org.junit.Test

class DnsWireTest {
    private fun query(name: String): ByteArray {
        val labels = name.split(".").flatMap {
            listOf(it.length.toByte()) + it.toByteArray().toList()
        }.toByteArray()
        return byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0) +
            labels + byteArrayOf(0, 0, 1, 0, 1)
    }

    @Test fun readsQuestionName() {
        val q = DnsWire.readQuery(query("ads.example.com"))
        assertEquals("ads.example.com", q?.name)
        assertEquals(0x1234, q?.id)
    }

    @Test fun rejectsTruncatedQuestion() {
        val data = query("ads.example.com")
        assertNull(DnsWire.readQuery(data, data.size - 2))
    }

    @Test fun rejectsResponseAsQuery() {
        val data = query("ads.example.com")
        data[2] = 0x81.toByte()
        assertNull(DnsWire.readQuery(data))
    }

    @Test fun validatesMatchingResponse() {
        val q = query("ads.example.com")
        val response = DnsWire.nxdomain(q)
        assertTrue(DnsWire.isResponseTo(q, response))
        response[0] = 0x55
        assertFalse(DnsWire.isResponseTo(q, response))
    }

    @Test fun buildsNxDomainResponse() {
        val response = DnsWire.nxdomain(query("ads.example.com"))
        assertTrue((response[2].toInt() and 0x80) != 0)
        assertEquals(3, response[3].toInt() and 0x0f)
        assertEquals(0, response[6].toInt() or response[7].toInt())
    }
}

package com.nexus.adguard.engine

import org.junit.Assert.*
import org.junit.Test

class DnsWireTest {
    private fun query(name: String): ByteArray {
        val labels = name.split(".").flatMap { listOf(it.length.toByte()) + it.toByteArray().toList() }.toByteArray()
        return byteArrayOf(0x12,0x34,0x01,0x00,0x00,0x01,0,0,0,0,0,0) +
            labels + byteArrayOf(0,0,1,0,1)
    }
    @Test fun readsQuestionName() {
        val q = DnsWire.readQuery(query("ads.example.com"))
        assertEquals("ads.example.com", q?.name)
        assertEquals(0x1234, q?.id)
    }
    @Test fun parsesIpv6HopByHopExtensionBeforeUdpDns() {
        val dns = query("ads.example.com")
        val packet = ByteArray(40 + 8 + 8 + dns.size)
        packet[0] = 0x60
        val payload = 8 + 8 + dns.size
        packet[4] = (payload ushr 8).toByte()
        packet[5] = payload.toByte()
        packet[6] = 0 // Hop-by-Hop Options
        packet[7] = 64
        packet[40] = 17 // next header: UDP
        packet[41] = 0 // 8-byte extension header
        packet[48] = 0x30; packet[49] = 0x39 // source port 12345
        packet[50] = 0; packet[51] = 53
        val udpLength = 8 + dns.size
        packet[52] = (udpLength ushr 8).toByte()
        packet[53] = udpLength.toByte()
        dns.copyInto(packet, 56)
        val parsed = UdpDnsPacket.parse(packet, packet.size)
        assertNotNull(parsed)
        assertEquals("ads.example.com", DnsWire.readQuery(parsed!!.dns)?.name)
    }

    @Test fun rejectsNonInitialIpv6Fragment() {
        val packet = ByteArray(40 + 8 + 8)
        packet[0] = 0x60
        packet[4] = 0; packet[5] = 16
        packet[6] = 44 // Fragment header
        packet[40] = 17
        packet[42] = 0; packet[43] = 8 // non-zero fragment offset
        assertNull(UdpDnsPacket.parse(packet, packet.size))
    }

    @Test fun buildsNxDomainResponse() {
        val response = DnsWire.nxdomain(query("ads.example.com"))
        assertTrue((response[2].toInt() and 0x80) != 0)
        assertEquals(3, response[3].toInt() and 0x0f)
        assertEquals(0, response[6].toInt() or response[7].toInt())
    }
}

package com.nexus.adguard.engine

/**
 * Parses unfragmented IPv4/IPv6 UDP DNS packets from the Android VPN TUN.
 * Only DNS requests addressed to UDP/53 are accepted.
 */
object UdpDnsPacket {
    data class Parsed internal constructor(
        internal val original: ByteArray,
        internal val ipVersion: Int,
        internal val ipHeaderLength: Int,
        internal val udpOffset: Int,
        val dns: ByteArray
    )

    fun parse(packet: ByteArray, length: Int = packet.size): Parsed? {
        if (length < 28 || length > packet.size) return null
        val version = (packet[0].toInt() ushr 4) and 0x0f
        return when (version) {
            4 -> parseIpv4(packet, length)
            6 -> parseIpv6(packet, length)
            else -> null
        }
    }

    private fun parseIpv4(b: ByteArray, length: Int): Parsed? {
        if (length < 20) return null
        val ihl = (b[0].toInt() and 0x0f) * 4
        if (ihl < 20 || length < ihl + 8 || (b[9].toInt() and 255) != 17) return null
        val total = u16(b, 2)
        if (total < ihl + 8 || total > length) return null
        val fragment = u16(b, 6)
        if ((fragment and 0x3fff) != 0) return null
        return parseUdp(b, total, 4, ihl)
    }

    private fun parseIpv6(b: ByteArray, length: Int): Parsed? {
        if (length < 48) return null
        val payloadLength = u16(b, 4)
        val end = 40 + payloadLength
        if (end > length || payloadLength < 8) return null
        var next = b[6].toInt() and 255
        var offset = 40
        var steps = 0
        while (next != 17 && steps++ < 8) {
            when (next) {
                0, 43, 60 -> {
                    if (offset + 2 > end) return null
                    val following = b[offset].toInt() and 255
                    val size = ((b[offset + 1].toInt() and 255) + 1) * 8
                    if (size < 8 || offset + size > end) return null
                    next = following
                    offset += size
                }
                44 -> {
                    if (offset + 8 > end) return null
                    val following = b[offset].toInt() and 255
                    val fragment = u16(b, offset + 2)
                    // Only an atomic/initial fragment can be parsed without reassembly.
                    if ((fragment and 0xfff8) != 0 || (fragment and 1) != 0) return null
                    next = following
                    offset += 8
                }
                51 -> {
                    if (offset + 2 > end) return null
                    val following = b[offset].toInt() and 255
                    val size = ((b[offset + 1].toInt() and 255) + 2) * 4
                    if (size < 8 || offset + size > end) return null
                    next = following
                    offset += size
                }
                else -> return null
            }
        }
        if (next != 17 || offset + 8 > end) return null
        return parseUdp(b, end, 6, offset)
    }

    private fun parseUdp(b: ByteArray, end: Int, version: Int, udpOffset: Int): Parsed? {
        if (udpOffset + 8 > end) return null
        val destinationPort = u16(b, udpOffset + 2)
        val udpLength = u16(b, udpOffset + 4)
        if (destinationPort != 53 || udpLength < 20 || udpOffset + udpLength > end) return null
        val dns = b.copyOfRange(udpOffset + 8, udpOffset + udpLength)
        if (DnsWire.readQuery(dns) == null) return null
        return Parsed(b.copyOfRange(0, end), version, if (version == 4) udpOffset else 40, udpOffset, dns)
    }

    /** Builds a reply by reversing the original IP/UDP endpoints and replacing DNS payload. */
    fun buildResponse(request: Parsed, dnsResponse: ByteArray): ByteArray {
        val out = request.original.copyOf(request.udpOffset + 8 + dnsResponse.size)
        val u = request.udpOffset
        val udpLength = 8 + dnsResponse.size
        if (request.ipVersion == 4) {
            for (i in 0 until 4) {
                val t = out[12 + i]; out[12 + i] = out[16 + i]; out[16 + i] = t
            }
            val totalLength = u + udpLength
            put16(out, 2, totalLength)
            out[10] = 0; out[11] = 0
            put16(out, 10, checksum(out, 0, request.ipHeaderLength))
        } else {
            for (i in 0 until 16) {
                val t = out[8 + i]; out[8 + i] = out[24 + i]; out[24 + i] = t
            }
            put16(out, 4, (u - 40) + udpLength)
        }

        val sourcePort = u16(out, u)
        put16(out, u, u16(request.original, u + 2))
        put16(out, u + 2, sourcePort)
        put16(out, u + 4, udpLength)
        out[u + 6] = 0; out[u + 7] = 0
        dnsResponse.copyInto(out, u + 8)

        val checksum = if (request.ipVersion == 4) {
            udpChecksumV4(out, u, udpLength)
        } else {
            udpChecksumV6(out, u, udpLength)
        }
        put16(out, u + 6, if (checksum == 0) 0xffff else checksum)
        return out
    }

    private fun udpChecksumV4(b: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        for (i in 12 until 20 step 2) sum += u16(b, i).toLong()
        sum += 17L + length
        sum += sumWords(b, offset, length)
        return finishChecksum(sum)
    }

    private fun udpChecksumV6(b: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        for (i in 8 until 40 step 2) sum += u16(b, i).toLong()
        sum += ((length ushr 16) and 0xffff).toLong()
        sum += (length and 0xffff).toLong()
        sum += 17L
        sum += sumWords(b, offset, length)
        return finishChecksum(sum)
    }

    private fun checksum(b: ByteArray, offset: Int, length: Int): Int =
        finishChecksum(sumWords(b, offset, length))

    private fun sumWords(b: ByteArray, offset: Int, length: Int): Long {
        var sum = 0L
        var i = offset
        while (i + 1 < offset + length) {
            sum += u16(b, i).toLong()
            i += 2
        }
        if (i < offset + length) sum += ((b[i].toInt() and 255) shl 8).toLong()
        return sum
    }

    private fun finishChecksum(initial: Long): Int {
        var sum = initial
        while ((sum ushr 16) != 0L) sum = (sum and 0xffff) + (sum ushr 16)
        return sum.toInt().inv() and 0xffff
    }

    private fun u16(b: ByteArray, p: Int) =
        ((b[p].toInt() and 255) shl 8) or (b[p + 1].toInt() and 255)

    private fun put16(b: ByteArray, p: Int, value: Int) {
        b[p] = (value ushr 8).toByte()
        b[p + 1] = value.toByte()
    }
}

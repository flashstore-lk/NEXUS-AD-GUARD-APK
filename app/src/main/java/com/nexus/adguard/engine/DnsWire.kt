package com.nexus.adguard.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Minimal DNS wire helpers for standard single-question UDP DNS messages. */
object DnsWire {
    data class Query(val name: String, val id: Int)

    fun readQuery(message: ByteArray, length: Int = message.size): Query? {
        if (length < 17 || u16(message, 4) < 1) return null
        val labels = ArrayList<String>()
        var p = 12
        var jumps = 0
        while (p < length && jumps++ < 128) {
            val size = message[p].toInt() and 0xff
            if (size == 0) break
            if ((size and 0xc0) == 0xc0 || size > 63 || p + size >= length) return null
            labels += String(message, p + 1, size, Charsets.US_ASCII)
            p += size + 1
        }
        if (labels.isEmpty() || p + 5 >= length) return null
        return Query(labels.joinToString(".").lowercase(), u16(message, 0))
    }

    fun nxdomain(query: ByteArray): ByteArray {
        val out = query.copyOf()
        if (out.size < 12) return out
        val flags = u16(out, 2)
        put16(out, 2, (flags or 0x8080) and 0xfff0 or 0x0003)
        put16(out, 6, 0)
        put16(out, 8, 0)
        put16(out, 10, 0)
        return out
    }

    private fun u16(b: ByteArray, p: Int) =
        ((b[p].toInt() and 255) shl 8) or (b[p + 1].toInt() and 255)

    private fun put16(b: ByteArray, p: Int, v: Int) {
        b[p] = (v ushr 8).toByte()
        b[p + 1] = v.toByte()
    }
}

/**
 * Parses UDP DNS packets addressed to the VPN's synthetic DNS address and builds
 * a response packet. Fragmented IP and IPv6 extension-header packets are ignored.
 */
object UdpDnsPacket {
    data class Parsed(
        val ipv6: Boolean,
        val sourceAddress: ByteArray,
        val destinationAddress: ByteArray,
        val sourcePort: Int,
        val destinationPort: Int,
        val dns: ByteArray
    )

    fun parse(packet: ByteArray, size: Int): Parsed? {
        if (size < 28) return null
        return when ((packet[0].toInt() ushr 4) and 15) {
            4 -> parseV4(packet, size)
            6 -> parseV6(packet, size)
            else -> null
        }
    }

    private fun parseV4(p: ByteArray, size: Int): Parsed? {
        val ihl = (p[0].toInt() and 15) * 4
        if (ihl < 20 || size < ihl + 8 || (p[9].toInt() and 255) != 17) return null
        val totalLength = u16(p, 2)
        if (totalLength < ihl + 8 || totalLength > size) return null
        // Non-initial or more-fragments IPv4 packets must be reassembled before DNS parsing.
        val frag = ((p[6].toInt() and 255) shl 8) or (p[7].toInt() and 255)
        if ((frag and 0x3fff) != 0) return null
        val udpLen = u16(p, ihl + 4)
        if (udpLen < 8 || ihl + udpLen > totalLength) return null
        val src = p.copyOfRange(12, 16)
        val dst = p.copyOfRange(16, 20)
        val sp = u16(p, ihl)
        val dp = u16(p, ihl + 2)
        if (dp != 53) return null
        return Parsed(false, src, dst, sp, dp, p.copyOfRange(ihl + 8, ihl + udpLen))
    }

    private fun parseV6(p: ByteArray, size: Int): Parsed? {
        if (size < 48) return null
        val payloadLen = u16(p, 4)
        val end = 40 + payloadLen
        if (payloadLen < 8 || end > size) return null
        var nextHeader = p[6].toInt() and 255
        var offset = 40
        var headers = 0
        // Walk supported IPv6 extension headers. Fragmented datagrams still require
        // reassembly and are deliberately rejected rather than misparsed.
        while (nextHeader != 17) {
            if (++headers > 8 || offset + 2 > end) return null
            val following = p[offset].toInt() and 255
            val headerLength = when (nextHeader) {
                0, 43, 60 -> ((p[offset + 1].toInt() and 255) + 1) * 8
                51 -> ((p[offset + 1].toInt() and 255) + 2) * 4
                44 -> {
                    if (offset + 8 > end) return null
                    val fragmentField = u16(p, offset + 2)
                    // Offset != 0 or M=1 means this packet is fragmented.
                    if ((fragmentField and 0xfff9) != 0) return null
                    8
                }
                // ESP is encrypted; No Next Header and unknown headers cannot carry
                // a directly inspectable UDP DNS payload.
                else -> return null
            }
            if (headerLength <= 0 || offset + headerLength > end) return null
            offset += headerLength
            nextHeader = following
        }
        if (offset + 8 > end) return null
        val sp = u16(p, offset)
        val dp = u16(p, offset + 2)
        val udpLen = u16(p, offset + 4)
        if (dp != 53 || udpLen < 8 || offset + udpLen > end) return null
        return Parsed(true, p.copyOfRange(8, 24), p.copyOfRange(24, 40), sp, dp,
            p.copyOfRange(offset + 8, offset + udpLen))
    }

    fun buildResponse(request: Parsed, dnsResponse: ByteArray): ByteArray {
        val ipHeader = if (request.ipv6) 40 else 20
        val udpLength = 8 + dnsResponse.size
        val total = ipHeader + udpLength
        val out = ByteArray(total)
        if (!request.ipv6) {
            out[0] = 0x45
            put16(out, 2, total)
            out[8] = 64
            out[9] = 17
            request.destinationAddress.copyInto(out, 12)
            request.sourceAddress.copyInto(out, 16)
            put16(out, 10, checksum(out, 0, 20))
        } else {
            out[0] = 0x60
            put16(out, 4, udpLength)
            out[6] = 17
            out[7] = 64
            request.destinationAddress.copyInto(out, 8)
            request.sourceAddress.copyInto(out, 24)
        }
        val u = ipHeader
        put16(out, u, request.destinationPort)
        put16(out, u + 2, request.sourcePort)
        put16(out, u + 4, udpLength)
        dnsResponse.copyInto(out, u + 8)
        val pseudo = if (request.ipv6) {
            ByteArray(40 + udpLength).also { b ->
                request.destinationAddress.copyInto(b, 0)
                request.sourceAddress.copyInto(b, 16)
                put32(b, 32, udpLength)
                b[39] = 17
                out.copyInto(b, 40, u, total)
            }
        } else {
            ByteArray(12 + udpLength).also { b ->
                request.destinationAddress.copyInto(b, 0)
                request.sourceAddress.copyInto(b, 4)
                b[9] = 17
                put16(b, 10, udpLength)
                out.copyInto(b, 12, u, total)
            }
        }
        var sum = checksum(pseudo, 0, pseudo.size)
        if (sum == 0) sum = 0xffff
        put16(out, u + 6, sum)
        return out
    }

    private fun checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            sum += ((data[i].toInt() and 255) shl 8) or (data[i + 1].toInt() and 255)
            i += 2
        }
        if (i < end) sum += (data[i].toInt() and 255) shl 8
        while ((sum ushr 16) != 0L) sum = (sum and 0xffff) + (sum ushr 16)
        return sum.inv().toInt() and 0xffff
    }

    private fun u16(b: ByteArray, p: Int) =
        ((b[p].toInt() and 255) shl 8) or (b[p + 1].toInt() and 255)

    private fun put16(b: ByteArray, p: Int, v: Int) {
        b[p] = (v ushr 8).toByte(); b[p + 1] = v.toByte()
    }

    private fun put32(b: ByteArray, p: Int, v: Int) {
        b[p] = (v ushr 24).toByte(); b[p + 1] = (v ushr 16).toByte()
        b[p + 2] = (v ushr 8).toByte(); b[p + 3] = v.toByte()
    }
}

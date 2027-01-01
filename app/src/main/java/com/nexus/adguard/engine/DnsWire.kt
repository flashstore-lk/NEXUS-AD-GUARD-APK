
package com.nexus.adguard.engine

/** Safe helpers for ordinary, single-question DNS messages. */
object DnsWire {

    data class Query(val name: String, val id: Int)

    fun readQuery(
        message: ByteArray,
        length: Int = message.size
    ): Query? {
        if (length < 17 || length > message.size) return null

        val flags = u16(message, 2)

        if ((flags and 0x8000) != 0 ||
            (flags and 0x7800) != 0
        ) return null

        if (u16(message, 4) != 1) return null

        val labels = ArrayList<String>()
        var p = 12
        var wireLength = 1
        var terminated = false

        while (p < length && labels.size <= 127) {
            val size = message[p].toInt() and 255
            p++

            if (size == 0) {
                terminated = true
                break
            }

            if ((size and 0xc0) != 0 ||
                size > 63 ||
                p + size > length
            ) return null

            wireLength += size + 1
            if (wireLength > 255) return null

            val bytes = message.copyOfRange(p, p + size)

            if (bytes.any {
                (it.toInt() and 255) !in 0x21..0x7e
            }) return null

            labels += String(bytes, Charsets.US_ASCII)
            p += size
        }

        if (!terminated || labels.isEmpty() || p + 4 > length) {
            return null
        }

        if (u16(message, p) == 0 ||
            u16(message, p + 2) == 0
        ) return null

        return Query(
            labels.joinToString(".").lowercase(),
            u16(message, 0)
        )
    }

    fun isResponseTo(
        query: ByteArray,
        response: ByteArray
    ): Boolean {
        if (query.size < 12 || response.size < 12) return false

        val qFlags = u16(query, 2)
        val rFlags = u16(response, 2)

        return (rFlags and 0x8000) != 0 &&
            (rFlags and 0x7800) == (qFlags and 0x7800) &&
            u16(query, 0) == u16(response, 0) &&
            u16(query, 4) == u16(response, 4)
    }

    fun nxdomain(query: ByteArray): ByteArray {
        return errorResponse(query, 3)
    }

    fun servfail(query: ByteArray): ByteArray {
        return errorResponse(query, 2)
    }

    private fun errorResponse(
        query: ByteArray,
        rcode: Int
    ): ByteArray {
        if (query.size < 12) return query.copyOf()

        val out = query.copyOf()
        val flags = u16(out, 2)

        put16(
            out,
            2,
            (flags or 0x8080) and 0xfff0 or rcode
        )

        put16(out, 6, 0)
        put16(out, 8, 0)
        put16(out, 10, 0)

        return out
    }

    private fun u16(b: ByteArray, p: Int): Int =
        ((b[p].toInt() and 255) shl 8) or
            (b[p + 1].toInt() and 255)

    private fun put16(b: ByteArray, p: Int, v: Int) {
        b[p] = (v ushr 8).toByte()
        b[p + 1] = v.toByte()
    }
}

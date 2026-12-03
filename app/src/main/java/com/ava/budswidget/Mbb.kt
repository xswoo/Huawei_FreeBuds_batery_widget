package com.ava.budswidget

import java.io.ByteArrayOutputStream

/**
 * Huawei "MBB" SPP framing, as used by FreeBuds over RFCOMM.
 *
 * Frame: 0x5A | len(2, BE) | 0x00 | service | command | TLV... | CRC16-XMODEM(2, BE)
 * where len = 2 (cmd) + TLV bytes + 1, and the CRC covers every byte before it.
 * Total frame size is therefore len + 5.
 */
object Mbb {
    const val MAGIC = 0x5A

    // Battery: read request/response and spontaneous notification.
    val CMD_BATTERY_READ = byteArrayOf(0x01, 0x08)
    val CMD_BATTERY_NOTIFY = byteArrayOf(0x01, 0x27)

    class Packet(val service: Int, val command: Int, val params: Map<Int, ByteArray>) {
        fun isCmd(cmd: ByteArray) =
            service == (cmd[0].toInt() and 0xFF) && command == (cmd[1].toInt() and 0xFF)

        override fun toString(): String =
            "cmd=%02X %02X ".format(service, command) +
                params.entries.joinToString(" ") { (k, v) -> "$k:[${v.toHex()}]" }
    }

    fun crc16(data: ByteArray, length: Int = data.size): Int {
        var crc = 0
        for (i in 0 until length) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
            }
            crc = crc and 0xFFFF
        }
        return crc
    }

    /** Build a read request: each param id is sent as an empty TLV. */
    fun readRequest(cmd: ByteArray, paramIds: List<Int>): ByteArray {
        val body = ByteArrayOutputStream()
        body.write(cmd)
        for (id in paramIds) {
            body.write(id)
            body.write(0)
        }
        val b = body.toByteArray()
        val len = b.size + 1
        val out = ByteArrayOutputStream()
        out.write(MAGIC)
        out.write((len shr 8) and 0xFF)
        out.write(len and 0xFF)
        out.write(0)
        out.write(b)
        val head = out.toByteArray()
        val crc = crc16(head)
        out.write((crc shr 8) and 0xFF)
        out.write(crc and 0xFF)
        return out.toByteArray()
    }

    /**
     * Incremental parser: feed raw bytes from the socket, get complete packets out.
     * Resyncs on the 0x5A magic byte and drops frames with a bad CRC.
     */
    class Parser {
        private var buf = ByteArray(0)

        fun feed(data: ByteArray, n: Int, onBadFrame: (ByteArray) -> Unit = {}): List<Packet> {
            buf += data.copyOf(n)
            val out = mutableListOf<Packet>()
            while (true) {
                val start = buf.indexOfFirst { (it.toInt() and 0xFF) == MAGIC }
                if (start < 0) { buf = ByteArray(0); break }
                if (start > 0) buf = buf.copyOfRange(start, buf.size)
                if (buf.size < 6) break
                val len = ((buf[1].toInt() and 0xFF) shl 8) or (buf[2].toInt() and 0xFF)
                val total = len + 5
                if (len < 3 || total > 4096) { buf = buf.copyOfRange(1, buf.size); continue }
                if (buf.size < total) break
                val frame = buf.copyOfRange(0, total)
                buf = buf.copyOfRange(total, buf.size)
                val crc = ((frame[total - 2].toInt() and 0xFF) shl 8) or (frame[total - 1].toInt() and 0xFF)
                if (crc16(frame, total - 2) != crc) { onBadFrame(frame); continue }
                out += parseFrame(frame)
            }
            return out
        }

        private fun parseFrame(f: ByteArray): Packet {
            val params = linkedMapOf<Int, ByteArray>()
            var pos = 6
            val end = f.size - 2
            while (pos + 2 <= end) {
                val type = f[pos].toInt() and 0xFF
                val l = f[pos + 1].toInt() and 0xFF
                if (pos + 2 + l > end) break
                params[type] = f.copyOfRange(pos + 2, pos + 2 + l)
                pos += 2 + l
            }
            return Packet(f[4].toInt() and 0xFF, f[5].toInt() and 0xFF, params)
        }
    }
}

fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it) }

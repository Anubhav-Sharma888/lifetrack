package com.lifetrack.app.domain

/**
 * Pure Kotlin QR Code matrix generator (Byte mode, Error Correction Level L, Versions 1–4,
 * supporting up to 78 UTF-8 bytes — covers all `lifetrack://checkin/<id>` and
 * `lifetrack://session/<uuid>` deep links offline with zero third-party dependencies).
 */
data class QrMatrix(val size: Int, val modules: BooleanArray) {
    fun get(x: Int, y: Int): Boolean {
        if (x !in 0 until size || y !in 0 until size) return false
        return modules[y * size + x]
    }
}

object OfflineQrEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataBytes: Int,
        val ecBytes: Int,
        val alignmentCenters: IntArray
    )

    // ISO/IEC 18004 EC Level L (single block for versions 1..4)
    private val VERSIONS = arrayOf(
        VersionSpec(1, 21, 19, 7, intArrayOf()),
        VersionSpec(2, 25, 34, 10, intArrayOf(6, 18)),
        VersionSpec(3, 29, 55, 15, intArrayOf(6, 22)),
        VersionSpec(4, 33, 80, 20, intArrayOf(6, 26))
    )

    // Precomputed GF(256) exp/log tables with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    fun encode(text: String): QrMatrix {
        val bytes = text.toByteArray(Charsets.UTF_8)
        // Byte mode header (4 bits) + length (8 bits) + data bytes + terminator (up to 4 bits)
        val neededDataBytes = (12 + bytes.size * 8 + 7) / 8
        val spec = VERSIONS.firstOrNull { neededDataBytes <= it.dataBytes }
            ?: throw IllegalArgumentException("Payload exceeds offline QR Version 4 capacity (${bytes.size} bytes).")

        val codewords = buildDataCodewords(bytes, spec.dataBytes)
        val ec = reedSolomonRemainder(codewords, spec.ecBytes)
        val allBytes = ByteArray(codewords.size + ec.size)
        System.arraycopy(codewords, 0, allBytes, 0, codewords.size)
        System.arraycopy(ec, 0, allBytes, codewords.size, ec.size)

        val size = spec.size
        val modules = BooleanArray(size * size)
        val reserved = BooleanArray(size * size)

        fun setModule(x: Int, y: Int, dark: Boolean, reserve: Boolean = true) {
            if (x !in 0 until size || y !in 0 until size) return
            modules[y * size + x] = dark
            if (reserve) reserved[y * size + x] = true
        }

        // Finder patterns + separators
        drawFinder(0, 0, ::setModule)
        drawFinder(size - 7, 0, ::setModule)
        drawFinder(0, size - 7, ::setModule)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = i % 2 == 0
            setModule(i, 6, dark)
            setModule(6, i, dark)
        }

        // Alignment patterns (skip corners overlapping finder patterns)
        for (cy in spec.alignmentCenters) {
            for (cx in spec.alignmentCenters) {
                val overlapsFinder =
                    (cx <= 8 && cy <= 8) ||
                        (cx >= size - 9 && cy <= 8) ||
                        (cx <= 8 && cy >= size - 9)
                if (!overlapsFinder) drawAlignment(cx, cy, ::setModule)
            }
        }

        // Dark module
        setModule(8, size - 8, true)

        // Reserve format info bits
        for (i in 0..8) {
            if (i != 6) {
                reserved[8 * size + i] = true
                reserved[i * size + 8] = true
            }
        }
        for (i in size - 8 until size) {
            reserved[8 * size + i] = true
            reserved[i * size + 8] = true
        }

        // Place data bits in zig-zag order + apply mask 0: (x + y) % 2 == 0
        var bitIndex = 0
        val totalBits = allBytes.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until size) {
                val upward = ((right + 1) and 2) == 0
                val y = if (upward) size - 1 - vert else vert
                for (dx in 0..1) {
                    val x = right - dx
                    if (reserved[y * size + x]) continue
                    val bit = if (bitIndex < totalBits) {
                        ((allBytes[bitIndex ushr 3].toInt() ushr (7 - (bitIndex and 7))) and 1) != 0
                    } else {
                        false
                    }
                    bitIndex++
                    val masked = if ((x + y) % 2 == 0) !bit else bit
                    modules[y * size + x] = masked
                }
            }
            right -= 2
        }

        // Format info for EC Level L (01) + Mask 0 (000) -> BCH encoded & XOR 0x5412 = 0x77C4
        val formatBits = 0x77C4
        for (i in 0..5) {
            setModule(8, i, ((formatBits ushr i) and 1) != 0)
        }
        setModule(8, 7, ((formatBits ushr 6) and 1) != 0)
        setModule(8, 8, ((formatBits ushr 7) and 1) != 0)
        setModule(7, 8, ((formatBits ushr 8) and 1) != 0)
        for (i in 9 until 15) {
            setModule(14 - i, 8, ((formatBits ushr i) and 1) != 0)
        }
        for (i in 0..7) {
            setModule(size - 1 - i, 8, ((formatBits ushr i) and 1) != 0)
        }
        for (i in 8 until 15) {
            setModule(8, size - 15 + i, ((formatBits ushr i) and 1) != 0)
        }

        return QrMatrix(size, modules)
    }

    private fun drawFinder(left: Int, top: Int, setModule: (Int, Int, Boolean, Boolean) -> Unit) {
        for (dy in -1..7) {
            for (dx in -1..7) {
                val x = left + dx
                val y = top + dy
                val inBox = dx in 0..6 && dy in 0..6
                val dark = inBox && (dx == 0 || dx == 6 || dy == 0 || dy == 6 || (dx in 2..4 && dy in 2..4))
                setModule(x, y, dark, true)
            }
        }
    }

    private fun drawAlignment(cx: Int, cy: Int, setModule: (Int, Int, Boolean, Boolean) -> Unit) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                setModule(cx + dx, cy + dy, dist != 1, true)
            }
        }
    }

    private fun buildDataCodewords(bytes: ByteArray, capacity: Int): ByteArray {
        val bits = StringBuilder(capacity * 8)
        // Mode: Byte (0100)
        bits.append("0100")
        // Count: 8-bit length for versions 1..9
        bits.append(bytes.size.toString(2).padStart(8, '0'))
        for (b in bytes) {
            bits.append((b.toInt() and 0xFF).toString(2).padStart(8, '0'))
        }
        // Terminator
        val remaining = capacity * 8 - bits.length
        val term = minOf(4, remaining)
        repeat(term) { bits.append('0') }
        while (bits.length % 8 != 0) bits.append('0')

        val out = ByteArray(capacity)
        var idx = 0
        while (idx * 8 < bits.length && idx < capacity) {
            out[idx] = bits.substring(idx * 8, idx * 8 + 8).toInt(2).toByte()
            idx++
        }
        val pads = intArrayOf(0xEC, 0x11)
        var p = 0
        while (idx < capacity) {
            out[idx] = pads[p % 2].toByte()
            idx++
            p++
        }
        return out
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun generatorPolynomial(degree: Int): IntArray {
        var result = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(result.size + 1)
            val root = gfExp[i]
            for (j in result.indices) {
                next[j] = next[j] xor result[j]
                next[j + 1] = next[j + 1] xor gfMul(result[j], root)
            }
            result = next
        }
        return result
    }

    private fun reedSolomonRemainder(data: ByteArray, degree: Int): ByteArray {
        val gen = generatorPolynomial(degree)
        val rem = IntArray(degree)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, degree - 1)
            rem[degree - 1] = 0
            for (i in 0 until degree) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return ByteArray(degree) { rem[it].toByte() }
    }
}

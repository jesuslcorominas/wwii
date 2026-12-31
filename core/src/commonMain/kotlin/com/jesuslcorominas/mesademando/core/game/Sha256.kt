package com.jesuslcorominas.mesademando.core.game

/**
 * SHA-256 (FIPS 180-4). Written here, with 32-bit integer arithmetic only, so that every platform gives the
 * same result without a library. It is for public commitments and for mixing seeds, not for keeping secrets.
 */
object Sha256 {
    private const val BLOCK_BYTES = 64
    private const val LENGTH_BYTES = 8
    private const val ROUNDS = 64
    private const val HEX_DIGITS = "0123456789abcdef"

    private val INITIAL =
        intArrayOf(
            0x6a09e667,
            0xbb67ae85.toInt(),
            0x3c6ef372,
            0xa54ff53a.toInt(),
            0x510e527f,
            0x9b05688c.toInt(),
            0x1f83d9ab,
            0x5be0cd19,
        )

    /** The round constants of the standard, eight hexadecimal digits each. */
    private val K: IntArray =
        (
            "428a2f9871374491b5c0fbcfe9b5dba53956c25b59f111f1923f82a4ab1c5ed5" +
                "d807aa9812835b01243185be550c7dc372be5d7480deb1fe9bdc06a7c19bf174" +
                "e49b69c1efbe47860fc19dc6240ca1cc2de92c6f4a7484aa5cb0a9dc76f988da" +
                "983e5152a831c66db00327c8bf597fc7c6e00bf3d5a7914706ca635114292967" +
                "27b70a852e1b21384d2c6dfc53380d13650a7354766a0abb81c2c92e92722c85" +
                "a2bfe8a1a81a664bc24b8b70c76c51a3d192e819d6990624f40e3585106aa070" +
                "19a4c1161e376c082748774c34b0bcb5391c0cb34ed8aa4a5b9cca4f682e6ff3" +
                "748f82ee78a5636f84c878148cc7020890befffaa4506cebbef9a3f7c67178f2"
        ).chunked(8).map { it.toLong(16).toInt() }.toIntArray()

    /** The digest of [text] in UTF-8, as 64 lower-case hexadecimal digits. */
    fun hex(text: String): String =
        buildString {
            for (byte in digest(text.encodeToByteArray())) {
                append(HEX_DIGITS[(byte.toInt() ushr 4) and 0xf])
                append(HEX_DIGITS[byte.toInt() and 0xf])
            }
        }

    /** The 32 bytes of the digest of [message]. */
    fun digest(message: ByteArray): ByteArray {
        val padded = pad(message)
        val hash = INITIAL.copyOf()
        val w = IntArray(ROUNDS)
        for (block in padded.indices step BLOCK_BYTES) compress(hash, w, padded, block)
        return ByteArray(hash.size * Int.SIZE_BYTES) { i ->
            (hash[i / Int.SIZE_BYTES] ushr (24 - 8 * (i % Int.SIZE_BYTES))).toByte()
        }
    }

    private fun pad(message: ByteArray): ByteArray {
        val blocks = (message.size + 1 + LENGTH_BYTES + BLOCK_BYTES - 1) / BLOCK_BYTES
        val padded = message.copyOf(blocks * BLOCK_BYTES)
        padded[message.size] = 0x80.toByte()
        val bits = message.size * 8L
        for (i in 0 until LENGTH_BYTES) padded[padded.size - 1 - i] = (bits ushr (8 * i)).toByte()
        return padded
    }

    private fun compress(
        hash: IntArray,
        w: IntArray,
        bytes: ByteArray,
        block: Int,
    ) {
        for (t in 0 until 16) {
            val at = block + t * Int.SIZE_BYTES
            w[t] = (0 until Int.SIZE_BYTES).fold(0) { word, i -> (word shl 8) or (bytes[at + i].toInt() and 0xff) }
        }
        for (t in 16 until ROUNDS) {
            val s0 = w[t - 15].rotateRight(7) xor w[t - 15].rotateRight(18) xor (w[t - 15] ushr 3)
            val s1 = w[t - 2].rotateRight(17) xor w[t - 2].rotateRight(19) xor (w[t - 2] ushr 10)
            w[t] = w[t - 16] + s0 + w[t - 7] + s1
        }
        val v = hash.copyOf()
        for (t in 0 until ROUNDS) {
            val s1 = v[4].rotateRight(6) xor v[4].rotateRight(11) xor v[4].rotateRight(25)
            val choice = (v[4] and v[5]) xor (v[4].inv() and v[6])
            val t1 = v[7] + s1 + choice + K[t] + w[t]
            val s0 = v[0].rotateRight(2) xor v[0].rotateRight(13) xor v[0].rotateRight(22)
            val majority = (v[0] and v[1]) xor (v[0] and v[2]) xor (v[1] and v[2])
            v.copyInto(v, destinationOffset = 1, startIndex = 0, endIndex = v.size - 1)
            v[4] += t1
            v[0] = t1 + s0 + majority
        }
        for (i in hash.indices) hash[i] += v[i]
    }
}

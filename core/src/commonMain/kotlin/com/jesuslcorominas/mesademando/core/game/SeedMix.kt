package com.jesuslcorominas.mesademando.core.game

/**
 * The seed of a game that several players make together: each one gives a half (there may be more than two), and
 * nobody chooses the result alone.
 */
object SeedMix {
    private val HALF = Regex("[0-9a-f]{32}")

    /** Whether [text] is a half [seedOf] takes: 32 lower-case hexadecimal digits. */
    fun isHalf(text: String): Boolean = HALF.matches(text)

    /**
     * The seed of [halves], in seat order: the first 8 bytes, the most significant first, of the SHA-256 of the
     * text of all of them one after another. Throws [IllegalArgumentException] if one is not a half ([isHalf]).
     */
    fun seedOf(halves: List<String>): Long {
        require(halves.isNotEmpty()) { "A seed needs at least one half" }
        require(halves.all(::isHalf)) { "A half of a seed is 32 lower-case hexadecimal digits" }
        val digest = Sha256.digest(halves.joinToString("").encodeToByteArray())
        return (0 until Long.SIZE_BYTES).fold(0L) { seed, i -> (seed shl 8) or (digest[i].toLong() and 0xff) }
    }
}

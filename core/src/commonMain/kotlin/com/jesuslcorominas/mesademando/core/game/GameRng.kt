package com.jesuslcorominas.mesademando.core.game

/**
 * State of the game's random number generator: a single 64-bit word, stored in the game state and
 * serialized with it. Start one from a seed with [seeded].
 */
data class RngState(
    val value: Long,
) {
    companion object {
        fun seeded(seed: Long): RngState = RngState(seed)
    }
}

/**
 * Deterministic random number generator of the engine (SplitMix64). It only uses 64-bit integer
 * arithmetic, so the same state gives the same numbers on JVM, Native and Wasm, and its algorithm is
 * fixed by this code, not by a library version. Every function is pure: it returns the value and the
 * next state.
 */
object GameRng {
    // 0x9E3779B97F4A7C15, 0xBF58476D1CE4E5B9 and 0x94D049BB133111EB as signed Longs.
    private const val GAMMA = -0x61c8864680b583ebL
    private const val MIX_1 = -0x40a7b892e31b1a47L
    private const val MIX_2 = -0x6b2fb644ecceee15L
    private const val INT_BITS_SHIFT = 33
    private const val INT_RANGE = 1L shl 31

    /** The next 64 random bits. */
    fun nextLong(state: RngState): Pair<Long, RngState> {
        val next = state.value + GAMMA
        var z = next
        z = (z xor (z ushr 30)) * MIX_1
        z = (z xor (z ushr 27)) * MIX_2
        return (z xor (z ushr 31)) to RngState(next)
    }

    /**
     * A number in `0 until bound`, every value equally likely: draws that would bias the result are
     * rejected and drawn again.
     */
    fun nextInt(
        state: RngState,
        bound: Int,
    ): Pair<Int, RngState> {
        require(bound > 0) { "bound must be positive, was $bound" }
        val limit = INT_RANGE - INT_RANGE % bound
        var current = state
        while (true) {
            val (bits, next) = nextLong(current)
            current = next
            val candidate = bits ushr INT_BITS_SHIFT
            if (candidate < limit) return (candidate % bound).toInt() to current
        }
    }
}

/** One die thrown during an action: [value] in `1..sides`. */
data class DieRoll(
    val sides: Int,
    val value: Int,
)

/**
 * The dice of one action. The engine creates it from the state's [RngState], the ruleset draws from
 * it, and the engine stores the final [state] in the resulting game state and reports the [rolls].
 * It is mutable but never outlives a single `GameEngine.apply`, so applying an action stays pure.
 */
class Dice(
    initial: RngState,
) {
    var state: RngState = initial
        private set

    private val thrown = mutableListOf<DieRoll>()

    /** Every die thrown with [roll], in order. */
    val rolls: List<DieRoll> get() = thrown.toList()

    /** A number in `0 until bound` that is not reported as a die roll (shuffles, tie breaks). */
    fun nextInt(bound: Int): Int {
        val (value, next) = GameRng.nextInt(state, bound)
        state = next
        return value
    }

    /** Throws a die of [sides] faces and records it. */
    fun roll(sides: Int = DEFAULT_SIDES): Int {
        val value = nextInt(sides) + 1
        thrown += DieRoll(sides, value)
        return value
    }

    companion object {
        const val DEFAULT_SIDES = 6
    }
}

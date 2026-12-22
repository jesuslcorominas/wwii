package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.game.GameRng
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.RngState

/**
 * The player's own generator for one phase: seeded from the game's seed, the side, the turn and the phase,
 * so the same game gives the same draws on every platform. It never reads nor advances the game's
 * generator ([GameState.rng]): the dice of the game are the same whatever the player draws.
 */
internal class AiRandom private constructor(
    private var state: RngState,
) {
    /** True with a chance of [permille] in a thousand. Draws nothing when [permille] is 0. */
    fun chance(permille: Int): Boolean {
        if (permille <= 0) return false
        val (value, next) = GameRng.nextInt(state, AiProfile.PERMILLE)
        state = next
        return value < permille
    }

    /** A number in `0 until bound`. */
    fun nextInt(bound: Int): Int {
        val (value, next) = GameRng.nextInt(state, bound)
        state = next
        return value
    }

    companion object {
        private const val MIX = 1_000_003L

        fun forPhase(game: GameState): AiRandom {
            var seed = game.seed
            seed = seed * MIX + game.activeSide.ordinal
            seed = seed * MIX + game.turn
            for (char in game.phase.value) seed = seed * MIX + char.code
            // One step of SplitMix64 spreads the bits of the mixed seed.
            return AiRandom(RngState(GameRng.nextLong(RngState(seed)).first))
        }
    }
}

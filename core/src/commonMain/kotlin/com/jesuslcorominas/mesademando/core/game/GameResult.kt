package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.nation.Side

/**
 * How a finished game ended, saved in [GameState.result]. Decided at the end of a campaign turn (see
 * `Victory`); once a game has a result, the engine rejects every action with [EngineRejection.GameOver].
 */
sealed interface GameResult {
    /** Campaign turn at whose end the game finished. */
    val turn: Int

    /**
     * [sides] won by [reason]. Allied sides win together: a victory of one side is also one of every side
     * allied with it, and `Victory.breakdown` says how much each of them weighed.
     */
    data class Won(
        val sides: List<Side>,
        val reason: VictoryReason,
        override val turn: Int,
    ) : GameResult {
        init {
            require(sides.isNotEmpty()) { "A victory needs at least one side" }
            require(Side.NEUTRAL !in sides) { "Neutrals never win" }
            require(sides.distinct().size == sides.size) { "A side may not appear more than once in the winners" }
        }
    }

    /** Nobody won, because of [reason]. */
    data class Drawn(
        override val turn: Int,
        val reason: DrawReason,
    ) : GameResult
}

/** The condition that gave the victory, in order of priority. */
enum class VictoryReason {
    /** Every major nation of the enemy with territory on the map is conquered. */
    SURRENDER,

    /** The enemy has no counter in play nor any to come. */
    ANNIHILATION,

    /** The winners have at least `victory.forceRatio` times the counters in play of the enemy, who has some. */
    FORCE_RATIO,

    /** The winners hold every city of a `HoldAll` condition. */
    HOLD_ALL_CITIES,

    /**
     * From the last turn of the campaign, the winners hold the minimum of a `HoldAtLeastAtEnd` condition that
     * applies to their coalition.
     */
    HOLD_CITIES_AT_END,
}

/** Why a game ended without a winner. */
enum class DrawReason {
    /** The last turn of the campaign ended without a winner and the rules say to stop there. */
    CAMPAIGN_OVER,

    /** Both coalitions met the same condition, the one of highest priority met, at the same time. */
    SIMULTANEOUS_VICTORY,
}

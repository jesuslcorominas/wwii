package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.nation.Side

/**
 * A move of a player (or of the AI) as data. A game is its initial state, its seed and the list of
 * actions; replaying the list gives the same state on any platform.
 *
 * Every action names the [side] that issues it, so that an online client can check that the right
 * player sent it.
 */
sealed interface GameAction {
    val side: Side

    /** Closes the current phase; the turn sequence of the ruleset decides what comes next. */
    data class EndPhase(
        override val side: Side,
    ) : GameAction

    /** Puts [counter] on [hex]: a counter of the initial deployment or a reinforcement. */
    data class PlaceCounter(
        override val side: Side,
        val counter: CounterId,
        val hex: HexCoord,
    ) : GameAction

    /** Moves [counter] along [path], hex by hex, without the hex it starts on. */
    data class MoveCounter(
        override val side: Side,
        val counter: CounterId,
        val path: List<HexCoord>,
    ) : GameAction

    /** Attacks [target] with [attackers]. */
    data class DeclareCombat(
        override val side: Side,
        val target: HexCoord,
        val attackers: List<CounterId>,
    ) : GameAction

    /** Loads [counter] onto the transport [carrier]. */
    data class Embark(
        override val side: Side,
        val counter: CounterId,
        val carrier: CounterId,
    ) : GameAction
}

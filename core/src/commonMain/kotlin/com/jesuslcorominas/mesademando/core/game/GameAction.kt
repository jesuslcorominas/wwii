package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side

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

    /**
     * Attacks the counters in [targets] with [attackers], declared before any die is thrown. The order
     * matters: casualties fall in the order of [attackers] and of [targets].
     */
    data class DeclareCombat(
        override val side: Side,
        val targets: List<HexCoord>,
        val attackers: List<CounterId>,
    ) : GameAction

    /**
     * Moves the land [counter] along [path] by land (empty if it starts next to [carrier]) and puts it
     * aboard the naval or air counter [carrier].
     */
    data class Embark(
        override val side: Side,
        val counter: CounterId,
        val carrier: CounterId,
        val path: List<HexCoord> = emptyList(),
    ) : GameAction

    /** Takes [counter] off its carrier onto [hex], next to the carrier. */
    data class Disembark(
        override val side: Side,
        val counter: CounterId,
        val hex: HexCoord,
    ) : GameAction

    /** Moves the winning attacker [counter] into [hex], emptied by the combat it has just won. */
    data class AdvanceAfterCombat(
        override val side: Side,
        val counter: CounterId,
        val hex: HexCoord,
    ) : GameAction

    /**
     * [side] ran out of time: what it has to place is placed by itself ([AutoPlacement]), it neither moves
     * nor attacks from here on, and its turn closes. What it had already played this turn stands.
     */
    data class LoseTurn(
        override val side: Side,
    ) : GameAction
}

/** This action with lists of its own, not shared with whoever built it (see [GameState.ownCopy]). */
internal fun GameAction.ownCopy(): GameAction =
    when (this) {
        is GameAction.MoveCounter -> copy(path = path.toList())
        is GameAction.DeclareCombat -> copy(targets = targets.toList(), attackers = attackers.toList())
        is GameAction.Embark -> copy(path = path.toList())
        is GameAction.EndPhase,
        is GameAction.PlaceCounter,
        is GameAction.Disembark,
        is GameAction.AdvanceAfterCombat,
        is GameAction.LoseTurn,
        -> this
    }

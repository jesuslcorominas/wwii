package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.jvm.JvmInline

/** Identifier of a player of a game (a person or an AI). */
@JvmInline
value class PlayerId(
    val value: String,
) {
    init {
        require(value.isNotBlank()) { "PlayerId must not be blank" }
    }

    override fun toString(): String = value
}

/**
 * Which sides each player plays. A player may play several sides (the Western Allies and the USSR in a
 * game of two): the turn sequence never merges them, so that player plays each side when its turn comes
 * and sends the actions of the active side. Not saved with the game yet: the online games will.
 */
data class PlayerSeats(
    val seats: Map<PlayerId, Set<Side>>,
) {
    init {
        require(seats.values.none { it.isEmpty() }) { "Every player plays at least one side" }
        val sides = seats.values.flatten()
        require(sides.distinct().size == sides.size) { "A side is played by one player only" }
        require(Side.NEUTRAL !in sides) { "Neutrals are not played" }
    }

    /** The player of [side], or null when nobody plays it. */
    fun playerOf(side: Side): PlayerId? = seats.entries.firstOrNull { side in it.value }?.key

    /** The sides [player] plays. */
    fun sidesOf(player: PlayerId): Set<Side> = seats[player].orEmpty()

    /** The player who has to act in [state]: the one of the active side. */
    fun activePlayer(state: GameState): PlayerId? = playerOf(state.activeSide)
}

package com.jesuslcorominas.mesademando.ui.newgame

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.PlayerSeats
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RulesDescription

/** Difficulty of the AI of a game, by the stable id of the AI profile it selects. */
enum class AiDifficulty(
    /** Id of the AI profile; the AI picks its default profile for an id it does not know. */
    val profileId: String,
) {
    EASY("easy"),
    NORMAL("normal"),
    HARD("hard"),
    ;

    companion object {
        /** The difficulty of [profileId], or [NORMAL] for an id it does not know (as the AI does). */
        fun ofProfile(profileId: String): AiDifficulty = entries.firstOrNull { it.profileId == profileId } ?: NORMAL
    }
}

/**
 * Who plays a side: a person at the device, by number ([Player]), or the AI. Several people take turns on one
 * device (hotseat) when the sides go to more than one player; a player may play several sides.
 */
sealed interface Seat {
    data class Player(
        val number: Int,
    ) : Seat {
        init {
            require(number >= 1) { "Players are numbered from 1" }
        }
    }

    data object Ai : Seat

    companion object {
        /** The first player: the person at the device when nobody else plays. */
        val YOU: Seat = Player(1)
        val AI: Seat = Ai
    }
}

/**
 * A game just set up and started: what it is played with, its initial state, who plays each side and the
 * difficulty of the AI. It is what the game destination (the board) receives.
 */
data class GameSession(
    val context: GameContext,
    val initialState: GameState,
    val seats: PlayerSeats,
    /** Profile id of the AI ([AiDifficulty.profileId]); kept even when no side is played by the AI. */
    val aiProfileId: String,
    /** Where the rules come from among the presets of the campaign. */
    val rules: RulesDescription,
    /** Sides that play, in the order of the catalog. */
    val sides: List<Side>,
) {
    /** Sides the people at the device play: those of every player but the AI. */
    val yourSides: Set<Side>
        get() =
            seats.seats
                .filterKeys { it != AI }
                .values
                .flatten()
                .toSet()

    /** The people at the device, by player number. */
    val humanPlayers: List<PlayerId>
        get() =
            seats.seats.keys
                .filter { it != AI }
                .sortedBy { playerNumber(it) }

    /** Whether several people take turns on the device. */
    val isHotseat: Boolean get() = humanPlayers.size > 1

    companion object {
        /** The person playing on this device: player 1. */
        val YOU = PlayerId("local")

        /** The AI, which plays every side no person does. */
        val AI = PlayerId("ai")

        private const val PLAYER_PREFIX = "local-"

        /** The id of player [number]: [YOU] for the first one, `local-n` for the rest. */
        fun playerId(number: Int): PlayerId {
            require(number >= 1) { "Players are numbered from 1" }
            return if (number == 1) YOU else PlayerId("$PLAYER_PREFIX$number")
        }

        /** The number of [player] (1 for [YOU]), or null for the AI or an id that is not a player of the device. */
        fun playerNumber(player: PlayerId): Int? =
            when {
                player == YOU -> 1
                player.value.startsWith(PLAYER_PREFIX) ->
                    player.value
                        .removePrefix(PLAYER_PREFIX)
                        .toIntOrNull()
                        ?.takeIf { it >= 2 }
                else -> null
            }
    }
}

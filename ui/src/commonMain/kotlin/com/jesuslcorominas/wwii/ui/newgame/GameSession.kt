package com.jesuslcorominas.wwii.ui.newgame

import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.PlayerId
import com.jesuslcorominas.wwii.core.game.PlayerSeats
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.RulesDescription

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

/** Who plays a side in a game against the AI. */
enum class Seat {
    YOU,
    AI,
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
    /** Sides the person at the device plays. */
    val yourSides: Set<Side> get() = seats.sidesOf(YOU)

    companion object {
        /** The person playing on this device. */
        val YOU = PlayerId("local")

        /** The AI, which plays every side the person does not. */
        val AI = PlayerId("ai")
    }
}

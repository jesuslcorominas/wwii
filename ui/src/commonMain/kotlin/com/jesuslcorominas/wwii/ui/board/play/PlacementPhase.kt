package com.jesuslcorominas.wwii.ui.board.play

import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameState

/** Which kind of placement the current phase is, as the ruleset says, never by the phase id. */
enum class PlacementPhase {
    /** The initial deployment: the first position of the turn sequence. */
    DEPLOYMENT,

    /** Any other phase that takes placements: the reinforcements of a turn. */
    REINFORCEMENTS,
    ;

    companion object {
        /** The placement phase [state] is in, or null if its phase takes no [GameAction.PlaceCounter]. */
        fun of(
            context: GameContext,
            state: GameState,
        ): PlacementPhase? {
            if (state.isOver) return null
            if (GameAction.PlaceCounter::class !in context.ruleset.actionsIn(state.phase)) return null
            val first =
                context.ruleset.turnSequence
                    .first()
                    .position
            return if (state.turn == first.turn && state.phase == first.phase) DEPLOYMENT else REINFORCEMENTS
        }
    }
}

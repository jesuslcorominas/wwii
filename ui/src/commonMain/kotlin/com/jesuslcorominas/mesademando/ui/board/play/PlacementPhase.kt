package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState

/**
 * Which kind of placement the current phase is, by what the active side has to place, never by the phase id
 * nor by its place in the turn sequence (a ruleset may have no deployment).
 */
enum class PlacementPhase {
    /** The initial deployment: the active side places counters waiting in its territory. */
    DEPLOYMENT,

    /** Any other phase that takes placements: the reinforcements of a turn. */
    REINFORCEMENTS,
    ;

    companion object {
        /**
         * The placement phase [state] is in, or null if its phase takes no [GameAction.PlaceCounter]. It is the
         * deployment when the active side had counters waiting to be deployed
         * ([CounterLocation.PendingDeployment]) when the phase opened, in [phaseStart]: once all of them are
         * placed, the phase is still the deployment.
         */
        fun of(
            context: GameContext,
            state: GameState,
            phaseStart: GameState = state,
        ): PlacementPhase? {
            if (state.isOver) return null
            if (GameAction.PlaceCounter::class !in context.ruleset.actionsIn(state.phase)) return null
            val side = state.activeSide
            val deploying =
                phaseStart.counters.any { (id, location) ->
                    location is CounterLocation.PendingDeployment &&
                        context.counter(id)?.nation?.let(phaseStart::sideOfOrNull) == side
                }
            return if (deploying) DEPLOYMENT else REINFORCEMENTS
        }

        /** The placement phase of [log], judged from the state its open phase started with. */
        fun of(log: PlayLog): PlacementPhase? = of(log.context, log.state, log.windowStart)
    }
}

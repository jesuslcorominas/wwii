package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState

/**
 * A computer player. It plays the current phase of the active side of [GameState]: it chooses actions,
 * each applied by the engine like a human's, and returns them in order. It never changes a state by any
 * other way, so the actions it returns are all a saved game needs: replaying them gives the same state
 * without calling the player again.
 *
 * Implementations must be deterministic: the same context and state give the same actions on every
 * platform. Any randomness comes from the game's seed, never from the clock, and never draws from the
 * game's own generator ([GameState.rng]).
 */
fun interface AiPlayer {
    /**
     * Plays the current phase of the active side, ending it with `EndPhase` (or with the game over). A
     * finished game gives an empty phase.
     */
    fun playPhase(
        context: GameContext,
        state: GameState,
    ): AiPhase
}

/**
 * What a player did in one phase: the [actions] applied in order, the [events] they produced and the
 * [state] they lead to. [state] is the result of applying [actions] to the starting state.
 */
data class AiPhase(
    val actions: List<GameAction>,
    val events: List<GameEvent>,
    val state: GameState,
)

/** Plays whole turns of a side with an [AiPlayer]. */
object AiTurn {
    /**
     * Plays phase after phase while the side that is active now keeps playing in the same turn and the
     * game is not over: the deployment of that side in turn 0, its four phases afterwards. Stops early if
     * a phase does not move the game on, so it never loops.
     */
    fun playTurn(
        player: AiPlayer,
        context: GameContext,
        state: GameState,
    ): AiPhase {
        val side = state.activeSide
        val turn = state.turn
        val actions = ArrayList<GameAction>()
        val events = ArrayList<GameEvent>()
        var current = state
        while (!current.isOver && current.activeSide == side && current.turn == turn) {
            val phase = player.playPhase(context, current)
            actions += phase.actions
            events += phase.events
            if (phase.state.position == current.position && !phase.state.isOver) {
                current = phase.state
                break
            }
            current = phase.state
        }
        return AiPhase(actions, events, current)
    }
}

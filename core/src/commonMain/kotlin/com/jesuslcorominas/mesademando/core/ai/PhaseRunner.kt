package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState

/**
 * Applies the player's actions through the engine during one phase and keeps what was applied. A rejected
 * action changes nothing and is not kept. The number of actions tried is capped by the budget, so a phase
 * always ends; closing the phase is never capped.
 */
internal class PhaseRunner(
    val context: GameContext,
    start: GameState,
    private val maxActions: Int,
) {
    private val engine = GameEngine(context)
    private val actions = ArrayList<GameAction>()
    private val events = ArrayList<GameEvent>()
    private var tried = 0

    var state: GameState = start
        private set

    /** Whether the budget of actions of the phase is spent. */
    val exhausted: Boolean get() = tried >= maxActions

    /** Actions the budget still lets the phase try. */
    val remaining: Int get() = (maxActions - tried).coerceAtLeast(0)

    /** Applies [action] if the budget allows it (or [force] says to ignore it) and the engine accepts it. */
    fun tryApply(
        action: GameAction,
        force: Boolean = false,
    ): Boolean {
        if ((exhausted && !force) || state.isOver) return false
        tried++
        return apply(action) is ActionResult.Applied
    }

    /** The state [action] would give now, without keeping it; null if the engine rejects it. */
    fun simulate(action: GameAction): GameState? = simulateFrom(state, action)

    /** The state [action] would give from [from], a state reached from the current one; null if rejected. */
    fun simulateFrom(
        from: GameState,
        action: GameAction,
    ): GameState? = (engine.apply(from, action) as? ActionResult.Applied)?.state

    /** Closes the phase: the engine's answer, applied if accepted. */
    fun endPhase(): ActionResult {
        if (state.isOver) return ActionResult.Applied(state, emptyList())
        return apply(GameAction.EndPhase(state.activeSide))
    }

    fun result(): AiPhase = AiPhase(actions.toList(), events.toList(), state)

    private fun apply(action: GameAction): ActionResult {
        val result = engine.apply(state, action)
        if (result is ActionResult.Applied) {
            state = result.state
            actions += action
            events += result.events
        }
        return result
    }
}

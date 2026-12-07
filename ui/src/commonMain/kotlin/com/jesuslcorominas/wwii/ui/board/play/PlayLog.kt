package com.jesuslcorominas.wwii.ui.board.play

import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameEvent
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.PhaseId
import com.jesuslcorominas.wwii.core.game.Rejection
import com.jesuslcorominas.wwii.core.game.ReplayResult
import com.jesuslcorominas.wwii.core.game.SavedGame
import com.jesuslcorominas.wwii.core.game.StandardRuleset

/**
 * A game as the interface plays it: its [initial] state, every action applied since ([actions]) and the
 * state they give ([state]). Immutable: each step returns a new log.
 *
 * Undo works inside one phase, [undoablePhase] (the movement phase): it takes the last action of that
 * phase out of the list and rebuilds the state from the one the phase started with ([windowStart]) and the
 * actions that remain. No action is added to undo another, so the saved game ([saved]) never holds an
 * undone action, and the rebuilt state is exactly the one the engine gives. Closing the phase, or any
 * action outside it, closes the window: what was played there can no longer be undone.
 *
 * It also keeps what the engine told of each action ([events], one list per action of [actions]), so the
 * game log of the interface is the same whether the game was just played or loaded and replayed.
 */
class PlayLog private constructor(
    val context: GameContext,
    val initial: GameState,
    val actions: List<GameAction>,
    val state: GameState,
    /** Index in [actions] of the first action that can still be undone. */
    private val windowFrom: Int,
    /** The state just before `actions[windowFrom]`. */
    val windowStart: GameState,
    val undoablePhase: PhaseId,
    /** Events of each action of [actions], in the same order. */
    val events: List<List<GameEvent>>,
) {
    private val engine get() = GameEngine(context)

    /** Actions of the open phase that can be undone, oldest first. */
    val undoable: List<GameAction> get() = actions.subList(windowFrom, actions.size)

    val canUndo: Boolean get() = state.phase == undoablePhase && windowFrom < actions.size

    /** The game as it is saved and replayed. */
    val saved: SavedGame get() = SavedGame(initial, actions)

    /** What [action] would do now, without keeping it: the engine's result on the current state. */
    fun preview(action: GameAction): ActionResult = engine.apply(state, action)

    /** Applies [action] with the engine; a rejected action leaves the log as it was. */
    fun apply(action: GameAction): Step =
        when (val result = engine.apply(state, action)) {
            is ActionResult.Rejected -> Step.Rejected(result.reason)
            is ActionResult.Applied -> Step.Applied(after(action, result.state, result.events), result.events)
        }

    /** The log with the last undoable action taken out, or this log if there is none. */
    fun undo(): PlayLog {
        if (!canUndo) return this
        val kept = actions.subList(windowFrom, actions.size - 1)
        val rebuilt =
            when (val replay = engine.replay(windowStart, kept)) {
                is ReplayResult.Completed -> replay.state
                // The engine is pure: actions it accepted once from the same state are accepted again.
                is ReplayResult.Failed ->
                    error(
                        "Replay of the phase failed at ${replay.index}: ${replay.reason.message}",
                    )
            }
        return PlayLog(
            context,
            initial,
            actions.dropLast(1),
            rebuilt,
            windowFrom,
            windowStart,
            undoablePhase,
            // The engine is pure: the actions kept told the same events when they were played.
            events.dropLast(1),
        )
    }

    private fun after(
        action: GameAction,
        next: GameState,
        told: List<GameEvent>,
    ): PlayLog {
        val all = actions + action
        val allEvents = events + listOf(told)
        // The window stays open while the action is played in the undoable phase and does not close it.
        val staysOpen = state.phase == undoablePhase && next.phase == undoablePhase && action !is GameAction.EndPhase
        return if (staysOpen) {
            PlayLog(context, initial, all, next, windowFrom, windowStart, undoablePhase, allEvents)
        } else {
            PlayLog(context, initial, all, next, all.size, next, undoablePhase, allEvents)
        }
    }

    /** Result of [apply]. */
    sealed interface Step {
        data class Applied(
            val log: PlayLog,
            val events: List<GameEvent>,
        ) : Step

        data class Rejected(
            val reason: Rejection,
        ) : Step
    }

    companion object {
        /**
         * A log for a game that started at [initial] and has played [actions] so far (replayed here). Nothing
         * of it can be undone: only what is played from now on.
         */
        fun of(
            context: GameContext,
            initial: GameState,
            actions: List<GameAction> = emptyList(),
            undoablePhase: PhaseId = StandardRuleset.MOVEMENT,
        ): PlayLog {
            // Replayed one action at a time, as the engine's replay does, keeping what each one told.
            val engine = GameEngine(context)
            val own = actions.toList()
            val told = ArrayList<List<GameEvent>>(own.size)
            var state = initial
            own.forEachIndexed { index, action ->
                when (val result = engine.apply(state, action)) {
                    is ActionResult.Applied -> {
                        state = result.state
                        told += result.events
                    }
                    is ActionResult.Rejected ->
                        throw IllegalArgumentException("Action $index is rejected: ${result.reason.message}")
                }
            }
            return PlayLog(context, initial, own, state, own.size, state, undoablePhase, told)
        }
    }
}

package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.StandardRuleset

/**
 * A game as the interface plays it: its [initial] state, every action applied since ([actions]) and the
 * state they give ([state]). Immutable: each step returns a new log.
 *
 * Undo works inside one phase: [undoablePhase] (the movement phase) and the phases that take placements
 * (the deployment and the reinforcements, as the ruleset says with
 * [com.jesuslcorominas.mesademando.core.game.Ruleset.actionsIn]). It takes the last action of that phase out of the
 * list ([undo]), or the placement of a given counter ([withdraw]), and rebuilds the state from the one the
 * phase started with ([windowStart]) and the actions that remain. No action is added to undo another, so the
 * saved game ([saved]) never holds an undone action, and the rebuilt state is exactly the one the engine
 * gives. Closing the phase, or any action outside it, closes the window: what was played there can no
 * longer be undone.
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

    val canUndo: Boolean get() = opensWindow(state) && windowFrom < actions.size

    /** Counters placed in the open phase that can still be withdrawn, in the order they were placed. */
    val placedThisPhase: List<CounterId>
        get() =
            if (opensWindow(
                    state,
                )
            ) {
                undoable.filterIsInstance<GameAction.PlaceCounter>().map { it.counter }
            } else {
                emptyList()
            }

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

    /**
     * The log without the placement of [counter] in the open phase, rebuilt from [windowStart] with the rest of
     * its actions; this log if [counter] was not placed in it, or if the engine refuses the actions without it.
     */
    fun withdraw(counter: CounterId): PlayLog {
        if (!opensWindow(state)) return this
        val window = undoable
        val index = window.indexOfLast { it is GameAction.PlaceCounter && it.counter == counter }
        if (index < 0) return this
        val kept = window.filterIndexed { i, _ -> i != index }
        var rebuilt = windowStart
        val told = ArrayList<List<GameEvent>>(kept.size)
        for (action in kept) {
            when (val result = engine.apply(rebuilt, action)) {
                is ActionResult.Rejected -> return this
                is ActionResult.Applied -> {
                    rebuilt = result.state
                    told += result.events
                }
            }
        }
        return PlayLog(
            context,
            initial,
            actions.subList(0, windowFrom) + kept,
            rebuilt,
            windowFrom,
            windowStart,
            undoablePhase,
            events.subList(0, windowFrom) + told,
        )
    }

    /** Whether the phase of [at] keeps a window of actions that can be undone. */
    private fun opensWindow(at: GameState): Boolean = opensWindow(context, at, undoablePhase)

    private fun after(
        action: GameAction,
        next: GameState,
        told: List<GameEvent>,
    ): PlayLog {
        val all = actions + action
        val allEvents = events + listOf(told)
        // The window stays open while the action is played in the undoable phase and does not close it.
        val staysOpen = opensWindow(state) && next.phase == state.phase && !action.closesPhase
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
         * A log for a game that started at [initial] and has played [actions] so far (replayed here). Only what
         * is played from now on can be undone, except in a phase that takes placements: what was placed in it
         * since it started can still be withdrawn, so a game loaded in the middle of its deployment or its
         * reinforcements goes on as it was left.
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
            // Where the open phase started: after the last action that closed one.
            var phaseFrom = 0
            var phaseStart = initial
            own.forEachIndexed { index, action ->
                when (val result = engine.apply(state, action)) {
                    is ActionResult.Applied -> {
                        state = result.state
                        told += result.events
                        if (action.closesPhase) {
                            phaseFrom = index + 1
                            phaseStart = state
                        }
                    }
                    is ActionResult.Rejected ->
                        throw IllegalArgumentException("Action $index is rejected: ${result.reason.message}")
                }
            }
            val placing = PlacementPhase.of(context, state) != null
            return if (placing) {
                PlayLog(context, initial, own, state, phaseFrom, phaseStart, undoablePhase, told)
            } else {
                PlayLog(context, initial, own, state, own.size, state, undoablePhase, told)
            }
        }

        /** Whether the phase of [state] keeps a window: [undoablePhase] or a phase that takes placements. */
        private fun opensWindow(
            context: GameContext,
            state: GameState,
            undoablePhase: PhaseId,
        ): Boolean = state.phase == undoablePhase || PlacementPhase.of(context, state) != null
    }
}

/**
 * Whether this action closes the phase it is played in. The phase after a lost turn may have the same name: the
 * side that lost it can play first in the next turn.
 */
internal val GameAction.closesPhase: Boolean get() = this is GameAction.EndPhase || this is GameAction.LoseTurn

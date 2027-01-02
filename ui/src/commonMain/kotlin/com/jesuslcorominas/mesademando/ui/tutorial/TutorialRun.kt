package com.jesuslcorominas.mesademando.ui.tutorial

import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.closesPhase
import com.jesuslcorominas.mesademando.ui.settings.AppSettings

/**
 * Where the guide of one game of the tutorial is. Immutable, and it never touches the game: it is told every
 * change of the log with [after], from the first one, and [next] only moves the guide.
 *
 * A practical step is completed by what the [people] do, never the AI. It is also left behind when the person
 * closes the phase it asks for without doing it, and skipped when it is entered with that phase already closed
 * in the turn being played (the deployment, at any later point). A reinforcements phase with nothing to place
 * does not count, so that step waits for a turn that brings reinforcements. Nothing moves the guide back.
 */
data class TutorialRun(
    /** Sides the person plays. */
    val people: Set<Side>,
    /** Step shown, counted from 1. */
    val current: Int = 1,
    /** Furthest step reached, in this game or an earlier one. */
    val furthest: Int = current,
    /** Whether the guide is over. */
    val finished: Boolean = false,
    /** Turn of the game, as last told. */
    private val turn: Int = 0,
    /** Last turn in which the person closed the phase of each action. */
    private val closed: Map<TutorialAction, Int> = emptyMap(),
) {
    val step: TutorialStep get() = TutorialScript.steps[current - 1]

    /** The «next» button: the following step that still makes sense, or the end of the guide after the last. */
    fun next(): TutorialRun =
        when {
            finished -> this
            current == TutorialScript.steps.size -> copy(finished = true)
            else -> enter(current + 1)
        }

    /** The guide after the game went from [previous] to [next]. An undone action changes nothing. */
    fun after(
        previous: PlayLog,
        next: PlayLog,
    ): TutorialRun {
        if (finished) return this
        val context = next.context
        val engine = GameEngine(context)
        var run = this
        var state = previous.state
        var phaseStart = previous.windowStart
        // One change can bring several actions (the phases that close themselves), each in its own phase.
        for (action in next.actions.drop(previous.actions.size)) {
            val applied = engine.apply(state, action) as? ActionResult.Applied ?: break
            if (action.side in people) {
                run = run.copy(turn = state.turn).played(context, action, state, phaseStart)
            }
            state = applied.state
            if (action.closesPhase) phaseStart = state
        }
        return run.copy(turn = next.state.turn)
    }

    /** The guide after the person's [action], applied to [state] in a phase that started with [phaseStart]. */
    private fun played(
        context: GameContext,
        action: GameAction,
        state: GameState,
        phaseStart: GameState,
    ): TutorialRun {
        var run = this
        val done =
            when (action) {
                is GameAction.MoveCounter, is GameAction.Embark -> TutorialAction.MOVE
                is GameAction.DeclareCombat -> TutorialAction.COMBAT
                is GameAction.PlaceCounter ->
                    phaseAction(context, state, phaseStart).takeIf { it == TutorialAction.REINFORCE }
                is GameAction.EndPhase, is GameAction.LoseTurn ->
                    phaseAction(context, state, phaseStart)?.also { run = copy(closed = closed + (it to turn)) }
                else -> null
            }
        return if (done != null && done == run.step.action) run.enter(run.current + 1) else run
    }

    /**
     * What the phase of [state] is for, told by the actions the ruleset takes in it; null for any other phase
     * and for reinforcements with nothing to place.
     */
    private fun phaseAction(
        context: GameContext,
        state: GameState,
        phaseStart: GameState,
    ): TutorialAction? {
        val allowed = context.ruleset.actionsIn(state.phase)
        return when {
            GameAction.MoveCounter::class in allowed -> TutorialAction.MOVE
            GameAction.DeclareCombat::class in allowed -> TutorialAction.COMBAT
            else ->
                when (PlacementPhase.of(context, state, phaseStart)) {
                    PlacementPhase.DEPLOYMENT -> TutorialAction.DEPLOY
                    PlacementPhase.REINFORCEMENTS ->
                        TutorialAction.REINFORCE.takeIf {
                            context.ruleset.placements(context, phaseStart).isNotEmpty()
                        }
                    null -> null
                }
        }
    }

    private fun enter(index: Int): TutorialRun {
        var target = index
        while (target < TutorialScript.steps.size && isBehind(TutorialScript.steps[target - 1].action)) target++
        return copy(current = target, furthest = maxOf(furthest, target))
    }

    private fun isBehind(action: TutorialAction?): Boolean {
        val closedIn = closed[action] ?: return false
        return action == TutorialAction.DEPLOY || closedIn == turn
    }

    companion object {
        /**
         * The guide of a new game of the tutorial with the saved progress: it goes on at the [furthest] step
         * reached, and starts again from the first one when it was never started or was already [completed].
         * A practical step it goes on at waits, as any other, for the phase it asks for.
         */
        fun resume(
            people: Set<Side>,
            furthest: Int,
            completed: Boolean,
        ): TutorialRun {
            val reached = furthest.coerceIn(1, TutorialScript.steps.size)
            return TutorialRun(people, current = if (completed) 1 else reached, furthest = reached)
        }
    }
}

/** These settings with the progress of [run]: what was already reached or completed is never lost. */
fun AppSettings.withTutorialProgress(run: TutorialRun): AppSettings =
    copy(
        tutorialFurthestStep = maxOf(tutorialFurthestStep, run.furthest),
        tutorialCompleted = tutorialCompleted || run.finished,
    )

/** These settings with the progress of the tutorial cleared, so that its guide starts again from the first step. */
fun AppSettings.withTutorialRestarted(): AppSettings = copy(tutorialFurthestStep = 0, tutorialCompleted = false)

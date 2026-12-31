package com.jesuslcorominas.mesademando.ui.game.ai

import com.jesuslcorominas.mesademando.core.ai.AiPlayer
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

/** A phase the AI has played or is playing: whose, which one and where its actions start in the log. */
data class AiPhaseMark(
    val side: Side,
    val phase: PhaseId,
    /** Index in [PlayLog.actions] of the first action of the phase. */
    val from: Int,
)

/** What the AI is doing now, for the «AI turn» layer. */
sealed interface AiActivity {
    val side: Side
    val phase: PhaseId

    /** Phases played by the AI since it took over, the current one last. */
    val marks: List<AiPhaseMark>

    /** Working out the actions of [phase]. */
    data class Thinking(
        override val side: Side,
        override val phase: PhaseId,
        override val marks: List<AiPhaseMark>,
    ) : AiActivity

    /** Showing the actions of [phase]: [done] of [total] are on the board, the last one marked by [highlights]. */
    data class Playing(
        override val side: Side,
        override val phase: PhaseId,
        override val marks: List<AiPhaseMark>,
        val done: Int,
        val total: Int,
        val highlights: BoardHighlights,
    ) : AiActivity
}

/**
 * Plays the phases of the sides the AI plays (every side not in [yourSides]) in a game of the interface.
 * Each phase is worked out by [player] on [compute], off the main thread, and its actions are then applied
 * to the log with the engine and handed out one by one, each kept on screen as long as [AiPacing] says for
 * the level of animation. The pace only decides when an action is shown, never which: the actions are the
 * ones of [player], in its order, whatever the level, a skip or a pause.
 *
 * While a phase is being played, [phaseStart] is the log at its start: the game saved there is consistent and,
 * as the AI is deterministic, playing on from it gives the same actions.
 */
class AiTurnDriver(
    private val yourSides: Set<Side>,
    private val player: AiPlayer,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    wait: (suspend (Long) -> Unit)? = null,
) {
    private val activityFlow = MutableStateFlow<AiActivity?>(null)
    private val skipped = MutableStateFlow(false)
    private val paused = MutableStateFlow(false)
    private val wait: suspend (Long) -> Unit = wait ?: { millis -> withTimeoutOrNull(millis) { skipped.first { it } } }

    private val stalledFlow = MutableStateFlow(false)
    private val failedFlow = MutableStateFlow(false)

    /** What the AI is doing; null while it is not playing. */
    val activity: StateFlow<AiActivity?> = activityFlow.asStateFlow()

    /**
     * Whether the last run stopped on a phase of the AI that did not move the game on. The AI of `core` always
     * closes its phases, so it should never happen; if it does, the person can still close the phase by hand.
     */
    val stalled: StateFlow<Boolean> = stalledFlow.asStateFlow()

    /**
     * Whether the last run stopped because the AI failed while working out a phase (it threw). The game is left
     * at the start of that phase, as [stalled] says too, so the person can close it by hand; the screen tells
     * them, and [dismissFailure] takes the notice away.
     */
    val failed: StateFlow<Boolean> = failedFlow.asStateFlow()

    /** The person has read the notice of [failed]. */
    fun dismissFailure() {
        failedFlow.value = false
    }

    /**
     * Whether the run has to start again after [next]: the last one stalled and [next] is still a phase of the
     * AI (the person closed the stalled one by hand), so nothing else would start it.
     */
    fun resumesAfter(next: GameState): Boolean = stalledFlow.value && plays(next)

    /** The log at the start of the phase the AI is playing, or null while it is not playing. */
    var phaseStart: PlayLog? = null
        private set

    /**
     * What saving keeps of [log], the game on screen: while the AI plays, the start of its phase. The phase the
     * AI has just closed is not in play any more, though it is still [phaseStart] until the next one starts.
     */
    fun savable(log: PlayLog): PlayLog = phaseStart?.takeIf { it.state.position == log.state.position } ?: log

    /** Whether the AI plays the phase of [state]: the game goes on and the active side is not a person's. */
    fun plays(state: GameState): Boolean = !state.isOver && state.activeSide !in yourSides

    /** Shows the rest of the AI's turn at once, with no pauses. */
    fun skipToEnd() {
        skipped.value = true
    }

    /** While [on], no action of the AI reaches the board (a menu is open over it). */
    fun pause(on: Boolean) {
        paused.value = on
    }

    /**
     * Plays from [start] while the AI plays the phase of the log, phase after phase, and returns the last log.
     * Every new log goes to [onStep], on the caller's dispatcher. [level] is read before each action, so a
     * change in the settings applies at once; [diceLevel] the same for the dice of a combat, which the system may
     * keep from rolling. Stops early if a phase of the AI does not move the game on or the AI fails while working
     * it out ([stalled], [failed]); a cancellation is not a failure and goes on up.
     */
    suspend fun run(
        start: PlayLog,
        level: () -> AnimationLevel,
        diceLevel: () -> AnimationLevel = level,
        onStep: (PlayLog) -> Unit,
    ): PlayLog {
        var log = start
        val marks = ArrayList<AiPhaseMark>()
        stalledFlow.value = false
        failedFlow.value = false
        try {
            while (plays(log.state)) {
                val state = log.state
                phaseStart = log
                marks += AiPhaseMark(state.activeSide, state.phase, log.actions.size)
                activityFlow.value = AiActivity.Thinking(state.activeSide, state.phase, marks.toList())
                val steps =
                    try {
                        withContext(compute) { phaseSteps(log) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        // Nothing of the phase reached the log: the game stays at its start, consistent.
                        failedFlow.value = true
                        null
                    }
                if (steps == null) {
                    stalledFlow.value = true
                    break
                }
                val last = steps.lastOrNull()
                if (last == null || (last.state.position == state.position && !last.state.isOver)) {
                    stalledFlow.value = true
                    break
                }
                log = show(log, steps, marks.toList(), level, diceLevel, onStep)
                // Lets the interface draw between phases, also where the computation shares its thread.
                yield()
            }
        } finally {
            activityFlow.value = null
            phaseStart = null
            skipped.value = false
        }
        return log
    }

    /** The logs after each action of the phase the AI plays from [log]: one per action, in order. */
    private fun phaseSteps(log: PlayLog): List<PlayLog> {
        val phase = player.playPhase(log.context, log.state)
        val steps = ArrayList<PlayLog>(phase.actions.size)
        var current = log
        for (action in phase.actions) {
            // The engine is pure: what it accepted from the same state for the AI it accepts again.
            current = (current.apply(action) as? PlayLog.Step.Applied)?.log ?: break
            steps += current
        }
        return steps
    }

    private suspend fun show(
        from: PlayLog,
        steps: List<PlayLog>,
        marks: List<AiPhaseMark>,
        level: () -> AnimationLevel,
        diceLevel: () -> AnimationLevel,
        onStep: (PlayLog) -> Unit,
    ): PlayLog {
        val state = from.state
        var before = from
        for ((index, step) in steps.withIndex()) {
            paused.first { !it }
            val pace = if (skipped.value) AnimationLevel.NONE else level()
            if (pace == AnimationLevel.NONE) {
                onStep(steps.last())
                return steps.last()
            }
            val action = step.actions.last()
            onStep(step)
            activityFlow.value =
                AiActivity.Playing(
                    side = state.activeSide,
                    phase = state.phase,
                    marks = marks,
                    done = index + 1,
                    total = steps.size,
                    highlights = AiPacing.highlights(from.context, before.state, action),
                )
            // A combat waits for all the rounds it threw, as the panel rolls them.
            val millis = AiPacing.millis(action, pace, step.events.lastOrNull().orEmpty(), diceLevel())
            if (millis > 0) wait(millis)
            before = step
        }
        return steps.last()
    }
}

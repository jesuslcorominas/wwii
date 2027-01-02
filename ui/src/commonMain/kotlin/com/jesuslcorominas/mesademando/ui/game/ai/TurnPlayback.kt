package com.jesuslcorominas.mesademando.ui.game.ai

import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.OtherTurnPace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** One action of a [TurnPlayback] on the board: the log after it, which one of how many, and what it marks. */
data class PlaybackFrame(
    /** The log after the action. */
    val log: PlayLog,
    /** Position of the action among the ones shown, counted from 0. */
    val index: Int,
    val total: Int,
    val highlights: BoardHighlights,
    /** Whether the rest was shown at once (a skip, or no animations at the normal pace): it marks nothing. */
    val jumped: Boolean = false,
)

/**
 * Shows on the board actions that are already played, one by one: the steps of a phase of the AI, of a player
 * online or of a turn played again. It does not know who played them, nor works anything out: it only decides when
 * each step reaches the board, never which steps there are or in what order.
 *
 * Each action stays on screen as long as [AiPacing] says for the level of animation and the pace of the turn of
 * the others; at [OtherTurnPace.STEP] an action that marks the map stays until [next]. [pause] holds the next
 * action back; [next] lets one through a pause, or cuts short the wait of the one on screen. [skipToEnd] shows the
 * rest at once, until [reset], once the pause is lifted.
 */
class TurnPlayback(
    wait: (suspend (Long) -> Unit)? = null,
) {
    private val skipped = MutableStateFlow(false)
    private val paused = MutableStateFlow(false)

    // Bumped by «next»: whatever is waiting at that moment stops waiting. A skip ends a wait too, not a pause.
    private val nexts = MutableStateFlow(0)
    private val awaitingFlow = MutableStateFlow(false)
    private val wait: suspend (Long) -> Unit =
        wait ?: { millis ->
            val seen = nexts.value
            withTimeoutOrNull(millis) { nextOrSkip(seen) }
        }

    /** Whether an action is on screen waiting for [next] ([OtherTurnPace.STEP]). */
    val awaitingNext: StateFlow<Boolean> = awaitingFlow.asStateFlow()

    /** Whether the actions are held back by [pause]. */
    val isPaused: StateFlow<Boolean> = paused.asStateFlow()

    /** While [on], no further action reaches the board, except one let through by [next]. */
    fun pause(on: Boolean) {
        paused.value = on
    }

    /** The next action: lets one through a pause, or ends the wait of the action on screen. */
    fun next() {
        nexts.value++
    }

    /** Shows the rest at once, with no pauses, until [reset]. */
    fun skipToEnd() {
        skipped.value = true
    }

    /** Takes back [skipToEnd], for the next playback. */
    fun reset() {
        skipped.value = false
    }

    /**
     * Shows [steps], the logs after each action from [from] in order, and returns the last one ([from] when there
     * are none). Every step goes to [onFrame], in order, except when the rest is shown at once: then only the last,
     * marked [PlaybackFrame.jumped]. [level], [diceLevel] and [pace] are read before each action, so a change in the
     * settings applies from the next one.
     */
    suspend fun show(
        from: PlayLog,
        steps: List<PlayLog>,
        level: () -> AnimationLevel,
        diceLevel: () -> AnimationLevel = level,
        pace: () -> OtherTurnPace = { OtherTurnPace.NORMAL },
        onFrame: (PlaybackFrame) -> Unit,
    ): PlayLog {
        if (steps.isEmpty()) return from
        var before = from
        // A «next» that ended the wait of an action brings the next one that marks the map, also through a pause.
        var through = false
        for ((index, step) in steps.withIndex()) {
            if (!through) holdWhilePaused()
            val animation = if (skipped.value) AnimationLevel.NONE else level()
            val rhythm = pace()
            if (skipped.value || (animation == AnimationLevel.NONE && rhythm == OtherTurnPace.NORMAL)) {
                onFrame(PlaybackFrame(steps.last(), steps.lastIndex, steps.size, BoardHighlights.NONE, jumped = true))
                return steps.last()
            }
            val action = step.actions.last()
            onFrame(
                PlaybackFrame(step, index, steps.size, AiPacing.highlights(from.context, before.state, action)),
            )
            val pressed = nexts.value
            if (AiPacing.waitsForNext(action, rhythm)) {
                awaitNext()
            } else {
                // A combat waits for all the rounds it threw, as the panel rolls them.
                val millis = AiPacing.millis(action, animation, step.events.lastOrNull().orEmpty(), diceLevel(), rhythm)
                if (millis > 0) wait(millis)
            }
            // An action that marks nothing (closing a phase) does not use it up.
            through = nexts.value != pressed || (through && !AiPacing.marks(action))
            before = step
        }
        return steps.last()
    }

    private suspend fun holdWhilePaused() {
        val seen = nexts.value
        combine(paused, nexts) { on, count -> !on || count != seen }.first { it }
    }

    private suspend fun awaitNext() {
        // Taken before it says it waits: a «next» seen as an answer to this wait is never lost.
        val seen = nexts.value
        awaitingFlow.value = true
        try {
            nextOrSkip(seen)
        } finally {
            awaitingFlow.value = false
        }
    }

    /** Returns at the first «next» after [seen] of them, or at a skip. */
    private suspend fun nextOrSkip(seen: Int) {
        combine(nexts, skipped) { count, skip -> count != seen || skip }.first { it }
    }
}

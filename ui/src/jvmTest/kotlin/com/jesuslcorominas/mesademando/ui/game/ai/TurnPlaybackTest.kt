package com.jesuslcorominas.mesademando.ui.game.ai

import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.RealGames
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.OtherTurnPace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Steps already played reach the board at the pace asked, all of them and in their order. */
class TurnPlaybackTest {
    private val start: PlayLog = RealGames.atMovement(RealGames.CLASSIC).let { (c, s) -> PlayLog.of(c, s) }

    /** The logs after each action of the movement phase the AI plays from [start], its closing included. */
    private val steps: List<PlayLog> by lazy {
        val phase = HeuristicAi(AiProfiles.NORMAL).playPhase(start.context, start.state)
        phase.actions.runningFold(start) { log, action -> (log.apply(action) as PlayLog.Step.Applied).log }.drop(1)
    }

    private val marked: Int by lazy { steps.count { AiPacing.marks(it.actions.last()) } }

    @Test
    fun `with no animations at the normal pace the rest is shown at once`() {
        val waits = ArrayList<Long>()
        val frames = ArrayList<PlaybackFrame>()
        val last =
            runBlocking { TurnPlayback { waits += it }.show(start, steps, { AnimationLevel.NONE }) { frames += it } }
        assertEquals(steps.last(), last)
        assertEquals(1, frames.size)
        assertTrue(frames.single().jumped)
        assertEquals(BoardHighlights.NONE, frames.single().highlights)
        assertEquals(emptyList(), waits)
    }

    @Test
    fun `the slow pace keeps every action that marks the map a while, also with no animations`() {
        assertTrue(marked > 1, "the phase marks the map")
        for (level in AnimationLevel.entries) {
            val waits = ArrayList<Long>()
            val frames = ArrayList<PlaybackFrame>()
            val playback = TurnPlayback { waits += it }
            val last =
                runBlocking {
                    playback.show(start, steps, { level }, pace = { OtherTurnPace.SLOW }) { frames += it }
                }
            assertEquals(steps.last(), last, "$level")
            assertEquals(steps, frames.map { it.log }, "every step, in order, at $level")
            assertEquals(marked, waits.size, "$level")
            assertTrue(waits.all { it >= AiPacing.SLOW_READ_MILLIS }, "$level: $waits")
        }
        val normal = ArrayList<Long>()
        val slow = ArrayList<Long>()
        runBlocking {
            TurnPlayback { normal += it }.show(start, steps, { AnimationLevel.FULL }) {}
            TurnPlayback { slow += it }.show(start, steps, { AnimationLevel.FULL }, pace = { OtherTurnPace.SLOW }) {}
        }
        assertTrue(slow.sum() >= normal.sum() * 2, "slow ${slow.sum()}, normal ${normal.sum()}")
    }

    @Test
    fun `step by step holds each action that marks the map until next`() {
        for (level in listOf(AnimationLevel.FULL, AnimationLevel.NONE)) {
            val waits = ArrayList<Long>()
            val frames = ArrayList<PlaybackFrame>()
            val playback = TurnPlayback { waits += it }
            var presses = 0
            val last =
                runBlocking(Dispatchers.Default) {
                    val running =
                        async { playback.show(start, steps, { level }, pace = { OtherTurnPace.STEP }) { frames += it } }
                    while (!running.isCompleted) {
                        if (playback.awaitingNext.value) {
                            // Nothing goes on until «next»: the action stays on the board.
                            val shown = frames.size
                            delay(HOLD_CHECK_MILLIS)
                            assertEquals(shown, frames.size, "held at $level")
                            presses++
                            playback.next()
                            while (playback.awaitingNext.value && frames.size == shown && !running.isCompleted) {
                                delay(1)
                            }
                        } else {
                            delay(1)
                        }
                    }
                    running.await()
                }
            assertEquals(steps.last(), last)
            assertEquals(steps, frames.map { it.log }, "$level")
            assertEquals(marked, presses, "one «next» per action that marks the map at $level")
            assertEquals(emptyList(), waits, "no wait on time at $level")
            assertFalse(playback.awaitingNext.value)
        }
    }

    @Test
    fun `next lets one action through a pause`() {
        val frames = ArrayList<PlaybackFrame>()
        val playback = TurnPlayback {}
        playback.pause(true)
        runBlocking(Dispatchers.Default) {
            val running = async { playback.show(start, steps, { AnimationLevel.FULL }) { frames += it } }
            delay(HOLD_CHECK_MILLIS)
            assertEquals(0, frames.size)
            playback.next()
            delay(HOLD_CHECK_MILLIS)
            assertEquals(1, frames.size)
            playback.pause(false)
            running.await()
        }
        assertEquals(steps, frames.map { it.log })
    }

    @Test
    fun `paused step by step, one next brings the next action that marks the map`() {
        val frames = ArrayList<PlaybackFrame>()
        val playback = TurnPlayback {}
        runBlocking(Dispatchers.Default) {
            val running =
                async {
                    playback.show(start, steps, { AnimationLevel.FULL }, pace = { OtherTurnPace.STEP }) {
                        frames +=
                            it
                    }
                }
            while (!playback.awaitingNext.value) delay(1)
            playback.pause(true)
            val marks = { frames.count { AiPacing.marks(it.log.actions.last()) } }
            repeat(2) { press ->
                val before = marks()
                playback.next()
                delay(HOLD_CHECK_MILLIS)
                assertEquals(before + 1, marks(), "press ${press + 1}")
            }
            playback.pause(false)
            while (!running.isCompleted) {
                if (playback.awaitingNext.value) playback.next()
                delay(1)
            }
        }
        assertEquals(steps, frames.map { it.log })
    }

    @Test
    fun `the pace is read before each action`() {
        val normal = ArrayList<Long>()
        runBlocking { TurnPlayback { normal += it }.show(start, steps, { AnimationLevel.FULL }) {} }
        val waits = ArrayList<Long>()
        var pace = OtherTurnPace.SLOW
        runBlocking {
            TurnPlayback { waits += it }.show(start, steps, { AnimationLevel.FULL }, pace = { pace }) {
                pace = OtherTurnPace.NORMAL
            }
        }
        assertTrue(AiPacing.marks(steps.first().actions.last()))
        assertTrue(waits.first() >= AiPacing.SLOW_READ_MILLIS)
        assertEquals(normal.drop(1), waits.drop(1), "from the second action on, the normal pace")
    }

    @Test
    fun `a skip shows the rest at once and the frames keep the actions`() {
        val frames = ArrayList<PlaybackFrame>()
        var playback: TurnPlayback? = null
        playback =
            TurnPlayback { if (frames.size == SKIP_AFTER) playback?.skipToEnd() }
        val last = runBlocking { playback.show(start, steps, { AnimationLevel.FULL }) { frames += it } }
        assertEquals(steps.last(), last)
        assertEquals(steps.take(SKIP_AFTER), frames.dropLast(1).map { it.log })
        assertTrue(frames.last().jumped)
        assertTrue(steps.last().actions.last() is GameAction.EndPhase)
    }

    private companion object {
        const val HOLD_CHECK_MILLIS = 50L
        const val SKIP_AFTER = 2
    }
}

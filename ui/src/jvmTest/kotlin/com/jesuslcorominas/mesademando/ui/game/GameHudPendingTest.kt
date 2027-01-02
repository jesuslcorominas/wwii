package com.jesuslcorominas.mesademando.ui.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The «next phase» button of the game screen counts the counters still to move, worked out off the composition
 * (on an unconfined dispatcher, so the count is there by the next frame, with no real waits), and a tap asks
 * about them even while that count is still on its way (on a dispatcher that never runs what it is given).
 */
class GameHudPendingTest {
    private val session by lazy { NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 21) }
    private val data: BoardData by lazy { runBlocking { BoardData.forGame(session.context) { RealData.read(it) } } }

    /** The new game deployed and played up to the first phase that takes moves. */
    private fun atMovement(): PlayLog {
        val context = session.context
        var log = PlayLog.of(context, session.initialState)
        while (GameAction.MoveCounter::class !in context.ruleset.actionsIn(log.state.phase)) {
            if (PlacementPhase.of(context, log.state) != null) {
                for (place in AutoDeployment.placeActive(context, log.state)) {
                    log = (log.apply(place) as? PlayLog.Step.Applied)?.log ?: log
                }
            }
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        return log
    }

    @Test
    fun theButtonCountsTheCountersStillToMoveAndNoneOutOfTheMovement() {
        val moving = atMovement()
        val expected = PhaseAdvance.unmovedCounters(moving)
        assertTrue(expected > 0, "the movement phase starts with counters to move")
        val advanced = (PhaseAdvance.advance(moving) as PhaseAdvance.Outcome.Advanced).log
        val settings = SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = LANGUAGE) } }
        var log by mutableStateOf(moving)
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) {
                AppTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) { log = it } }
            }
        }) { scene ->
            var time = frames(scene, 0L)
            assertEquals(listOf("$expected $PENDING"), pendingTexts(scene))

            log = advanced
            time = frames(scene, time)
            assertEquals(emptyList(), pendingTexts(scene))
        }
    }

    @Test
    fun aTapInTheMovementAsksAboutTheCountersStillToMoveBeforeTheirCountArrives() {
        val moving = atMovement()
        assertTrue(PhaseAdvance.unmovedCounters(moving) > 0)
        assertATapAsks(from = moving, to = moving)
    }

    @Test
    fun aTapRightAfterEnteringTheMovementAsksAboutTheCountersStillToMove() {
        // The log before the movement has nothing to move: its count, 0, must not decide the tap after it.
        val moving = atMovement()
        val before = beforeMovement()
        assertEquals(0, PhaseAdvance.unmovedCounters(before))
        assertATapAsks(from = before, to = moving)
    }

    /**
     * The game screen at [from], then at [to], with the count of the counters to move never arriving: a tap on
     * «next phase» opens the dialog that tells how many there are, and the phase does not close.
     */
    private fun assertATapAsks(
        from: PlayLog,
        to: PlayLog,
    ) {
        val expected = PhaseAdvance.unmovedCounters(to)
        val settings = SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = LANGUAGE) } }
        var log by mutableStateOf(from)
        var closed = false
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) {
                AppTheme {
                    GameHud(data, session, log, compute = NeverRuns) {
                        closed = true
                        log = it
                    }
                }
            }
        }) { scene ->
            var time = frames(scene, 0L)
            log = to
            time = frames(scene, time)
            assertEquals(emptyList(), pendingTexts(scene), "the count has not arrived")

            // The «next phase» button: the one whose label ends in the arrow of the phase buttons.
            val button =
                nodes(scene).first { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                        node.children.any { child ->
                            child.config
                                .getOrNull(SemanticsProperties.Text)
                                .orEmpty()
                                .any { it.text.endsWith(ARROW) }
                        }
                }
            button.config[SemanticsActions.OnClick].action!!.invoke()
            frames(scene, time)

            assertFalse(closed, "the phase does not close without asking")
            assertTrue(CONFIRM_TITLE in texts(scene), "the dialog asks")
            assertTrue("$expected $CONFIRM_TEXT" in texts(scene), "the dialog tells the counters of this log")
        }
    }

    /** The log of the phase before the first movement of the game. */
    private fun beforeMovement(): PlayLog {
        val context = session.context
        var log = PlayLog.of(context, session.initialState)
        while (true) {
            if (PlacementPhase.of(context, log.state) != null) {
                for (place in AutoDeployment.placeActive(context, log.state)) {
                    log = (log.apply(place) as? PlayLog.Step.Applied)?.log ?: log
                }
            }
            val next = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
            if (GameAction.MoveCounter::class in context.ruleset.actionsIn(next.state.phase)) return log
            log = next
        }
    }

    /** Every semantics node in [scene], the dialogs' too. */
    private fun nodes(scene: ImageComposeScene): List<SemanticsNode> {
        fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
        return scene.semanticsOwners.flatMap { it.unmergedRootSemanticsNode.all() }
    }

    private fun texts(scene: ImageComposeScene): List<String> =
        nodes(scene).flatMap { node ->
            node.config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .map { it.text }
        }

    /** The texts in [scene] that tell counters still to move. */
    private fun pendingTexts(scene: ImageComposeScene): List<String> = texts(scene).filter { it.endsWith(PENDING) }

    /** A dispatcher that keeps what it is given and never runs it: a computation that never ends. */
    private object NeverRuns : CoroutineDispatcher() {
        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) = Unit
    }

    private fun frames(
        scene: ImageComposeScene,
        start: Long,
    ): Long {
        var time = start
        repeat(SETTLE_FRAMES) {
            time += FRAME_NANOS
            scene.render(time)
        }
        return time
    }

    private companion object {
        val LANGUAGE = AppLanguage.ENGLISH
        const val PENDING = "counters not moved"
        const val ARROW = "→"
        const val CONFIRM_TITLE = "End the phase?"
        const val CONFIRM_TEXT = "counters have not moved."
        const val WIDTH = 844
        const val HEIGHT = 390
        const val SETTLE_FRAMES = 5
        const val FRAME_NANOS = 100_000_000L
    }
}

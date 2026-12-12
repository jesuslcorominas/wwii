package com.jesuslcorominas.wwii.ui.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.ui.TestData
import com.jesuslcorominas.wwii.ui.board.AutoDeployment
import com.jesuslcorominas.wwii.ui.board.BoardData
import com.jesuslcorominas.wwii.ui.board.RealData
import com.jesuslcorominas.wwii.ui.board.play.PlacementPhase
import com.jesuslcorominas.wwii.ui.board.play.PlayLog
import com.jesuslcorominas.wwii.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.wwii.ui.newgame.GameLibrary
import com.jesuslcorominas.wwii.ui.newgame.NewGameModel
import com.jesuslcorominas.wwii.ui.settings.AppLanguage
import com.jesuslcorominas.wwii.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.wwii.ui.settings.SettingsHost
import com.jesuslcorominas.wwii.ui.settings.SettingsRepository
import com.jesuslcorominas.wwii.ui.theme.WwiiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The «next phase» button of the game screen counts the counters still to move, worked out off the composition
 * (here on an unconfined dispatcher, so the count is there by the next frame, with no real waits).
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
        ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            SettingsHost(settings) {
                WwiiTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) { log = it } }
            }
        }.use { scene ->
            var time = frames(scene, 0L)
            assertEquals(listOf("$expected $PENDING"), pendingTexts(scene))

            log = advanced
            time = frames(scene, time)
            assertEquals(emptyList(), pendingTexts(scene))
        }
    }

    /** The texts in [scene] that tell counters still to move. */
    private fun pendingTexts(scene: ImageComposeScene): List<String> {
        fun SemanticsNode.texts(): List<String> =
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                children.flatMap { it.texts() }
        return scene.semanticsOwners
            .flatMap { it.unmergedRootSemanticsNode.texts() }
            .filter { it.endsWith(PENDING) }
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
        const val WIDTH = 844
        const val HEIGHT = 390
        const val SETTLE_FRAMES = 5
        const val FRAME_NANOS = 100_000_000L
    }
}

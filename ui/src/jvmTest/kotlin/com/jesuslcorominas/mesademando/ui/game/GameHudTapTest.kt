package com.jesuslcorominas.mesademando.ui.game

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.BOARD_TEST_TAG
import com.jesuslcorominas.mesademando.ui.board.play.MoveOptions
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.game.hud.NextStop
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.navigation.BackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A new game played on the game screen up to the first phase that takes moves of a side of the person: a tap
 * on one of its counters right after the phase is closed selects it (it does not inspect the hex).
 */
class GameHudTapTest {
    private val session by lazy { NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 21) }
    private val data: BoardData by lazy { runBlocking { BoardData.forGame(session.context) { RealData.read(it) } } }

    /** The new game deployed and played up to the phase of the person whose next stop is the one that takes moves. */
    private fun beforeMovement(): PlayLog {
        val context = session.context
        var log = PlayLog.of(context, session.initialState)
        while (!(log.state.activeSide in session.yourSides && nextTakesMoves(log))) {
            if (PlacementPhase.of(context, log.state) != null) {
                for (place in AutoDeployment.placeActive(context, log.state)) {
                    log = (log.apply(place) as? PlayLog.Step.Applied)?.log ?: log
                }
            }
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        return log
    }

    private fun nextTakesMoves(log: PlayLog): Boolean {
        val next = PhaseAdvance.nextStop(log.context, log.state) as? NextStop.Phase ?: return false
        return GameAction.MoveCounter::class in log.context.ruleset.actionsIn(next.phase)
    }

    @Test
    fun aTapAfterPassingToMovementSelectsTheCounter() {
        val context = session.context
        val before = beforeMovement()
        val moving = (PhaseAdvance.advance(before) as PhaseAdvance.Outcome.Advanced).log
        val state = moving.state
        val counter =
            state.counters.keys
                .filter {
                    state.locationOf(it) is CounterLocation.OnMap &&
                        state.sideOfOrNull(context.counter(it)!!.nation) == state.activeSide
                }.sortedBy { it.value }
                .first { MoveOptions.of(context, state, it)?.isEmpty == false }
        val hex = (state.locationOf(counter) as CounterLocation.OnMap).hex
        val dispatcher = BackDispatcher()
        val settings = SettingsRepository(InMemoryKeyValueStore())
        var log by mutableStateOf(before)
        var camera: BoardCamera? = null
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                SettingsHost(settings) {
                    AppTheme {
                        val cam = rememberBoardCamera(data)
                        camera = cam
                        GameHud(data, session, log, camera = cam, compute = Dispatchers.Unconfined) { log = it }
                    }
                }
            }
        }) { scene ->
            var time = frames(scene, 0L)
            log = moving
            camera!!.zoomToPlay(data, hex, 1f)
            time = frames(scene, time)

            // The camera works in the coordinates of the board, which sits under the top bar of the HUD: the tap
            // goes to the scene moved by where the board is in it.
            val onBoard = camera!!.state.toScreen(data.geometry.center(hex))
            tapAt(scene, onBoard + boardOrigin(scene), time)

            assertTrue(dispatcher.intercepts, "the counter is selected, so «back» drops it")
        }
    }

    /** Top left corner of the board in [scene], from the node with [BOARD_TEST_TAG]. */
    private fun boardOrigin(scene: ImageComposeScene): Offset {
        fun SemanticsNode.board(): SemanticsNode? =
            if (config.getOrNull(SemanticsProperties.TestTag) == BOARD_TEST_TAG) {
                this
            } else {
                children.firstNotNullOfOrNull { it.board() }
            }
        val board = scene.semanticsOwners.firstNotNullOf { it.unmergedRootSemanticsNode.board() }
        return board.boundsInRoot.topLeft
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

    /** A tap at [point], then frames past the wait for a second tap, in real time. */
    private suspend fun tapAt(
        scene: ImageComposeScene,
        point: Offset,
        start: Long,
    ) {
        var time = start
        scene.sendPointerEvent(PointerEventType.Move, point, timeMillis = time / NANOS_PER_MILLI)
        scene.sendPointerEvent(PointerEventType.Press, point, timeMillis = time / NANOS_PER_MILLI)
        time += FRAME_NANOS
        scene.render(time)
        scene.sendPointerEvent(PointerEventType.Release, point, timeMillis = time / NANOS_PER_MILLI)
        repeat(SETTLE_FRAMES) {
            delay(TAP_WAIT_MILLIS)
            time += FRAME_NANOS
            scene.render(time)
        }
    }

    private companion object {
        const val WIDTH = 1280
        const val HEIGHT = 800
        const val SETTLE_FRAMES = 10
        const val FRAME_NANOS = 100_000_000L
        const val NANOS_PER_MILLI = 1_000_000L
        const val TAP_WAIT_MILLIS = 60L
    }
}

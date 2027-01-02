package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.SampleCampaign
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.navigation.BackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * A tap on the board plays on the game as it is now, not as it was when the board was first composed: after
 * the log changes from outside (a placement, a phase closed), a tap acts on the new one.
 */
class BoardTapTest {
    private val data = RealData.board

    @Test
    fun aTapSeesTheLogOfTheLatestComposition() {
        val context = data.context
        val start = GameEngine(context).start(SampleCampaign.SEED)
        val fresh = PlayLog.of(context, start)
        val place = AutoDeployment.placeActive(context, start).first()
        val placed = (fresh.apply(place) as PlayLog.Step.Applied).log
        var log by mutableStateOf(fresh)
        var camera: BoardCamera? = null
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            AppTheme {
                val cam = rememberBoardCamera(data)
                camera = cam
                PlayableBoard(
                    data = data,
                    log = log,
                    onLog = { log = it },
                    humanSides = setOf(start.activeSide),
                    modifier = Modifier.fillMaxSize(),
                    camera = cam,
                )
            }
        }) { scene ->
            var time = 0L

            fun frames(count: Int) =
                repeat(count) {
                    time += FRAME_NANOS
                    scene.render(time)
                }

            frames(SETTLE_FRAMES)
            log = placed
            frames(SETTLE_FRAMES)
            camera!!.zoomToPlay(data, place.hex, 1f)
            frames(SETTLE_FRAMES)

            val point = camera!!.state.toScreen(data.geometry.center(place.hex))
            tapAt(scene, point, time).also { time = it }

            assertEquals(emptyList(), log.placedThisPhase, "the tap withdrew the counter placed")
            assertIs<CounterLocation.PendingDeployment>(log.state.locationOf(place.counter))
        }
    }

    @Test
    fun aTapAfterThePhaseClosesSelectsTheCounterToMove() {
        val (context, atMovement) = RealGames.atMovement(RealGames.CLASSIC)
        val before = PlayLog.of(context, AutoDeployment.start(context, SampleCampaign.SEED))
        val moving = PlayLog.of(context, atMovement)
        val counter =
            atMovement.counters.keys
                .filter { atMovement.sideOfOrNull(context.counter(it)!!.nation) == atMovement.activeSide }
                .sortedBy { it.value }
                .first { MoveOptions.of(context, atMovement, it)?.isEmpty == false }
        val hex = (atMovement.locationOf(counter) as CounterLocation.OnMap).hex
        val dispatcher = BackDispatcher()
        var log by mutableStateOf(before)
        var camera: BoardCamera? = null
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                AppTheme {
                    val cam = rememberBoardCamera(data)
                    camera = cam
                    PlayableBoard(
                        data = data,
                        log = log,
                        onLog = { log = it },
                        humanSides = setOf(atMovement.activeSide),
                        modifier = Modifier.fillMaxSize(),
                        camera = cam,
                    )
                }
            }
        }) { scene ->
            var time = 0L
            repeat(SETTLE_FRAMES) {
                time += FRAME_NANOS
                scene.render(time)
            }
            log = moving
            camera!!.zoomToPlay(data, hex, 1f)
            repeat(SETTLE_FRAMES) {
                time += FRAME_NANOS
                scene.render(time)
            }

            tapAt(scene, camera!!.state.toScreen(data.geometry.center(hex)), time)

            assertTrue(dispatcher.intercepts, "the counter is selected, so «back» drops it")
        }
    }

    /** A tap at [point], then frames past the wait for a second tap, in real time. The time it ends at. */
    private suspend fun tapAt(
        scene: ImageComposeScene,
        point: Offset,
        start: Long,
    ): Long {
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
        return time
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

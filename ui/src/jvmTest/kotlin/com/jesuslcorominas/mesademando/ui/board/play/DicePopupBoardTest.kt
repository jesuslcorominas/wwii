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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.navigation.BackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_continue
import com.jesuslcorominas.mesademando.ui.resources.combat_roll
import com.jesuslcorominas.mesademando.ui.resources.combat_tap_to_close
import com.jesuslcorominas.mesademando.ui.resources.hud_close
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The popup of the roll on the real board (#203): it opens when the player rolls, «Back» (system back, gesture,
 * `Esc`) skips the roll and then closes it, the screen reader hears the result once, and the panel keeps it after.
 */
class DicePopupBoardTest {
    private val data = RealData.board

    /** A game in the combat phase and the hex of a combat that rolls with no war to declare. */
    private fun aCombat(): Pair<PlayLog, HexCoord> {
        val base = RealGames.atCombat(RealGames.CLASSIC)
        for (seed in 1L..MAX_SEED) {
            val log = PlayLog.of(base.context, base.state.copy(rng = RngState.seeded(seed)))
            val interaction = CombatInteraction(setOf(log.state.activeSide))
            for (hex in CombatOptions.targets(log.context, log.state)) {
                val declaring = interaction.tap(log, CombatSelection.None, hex, true).selection
                if (declaring !is CombatSelection.Declaring || declaring.legal == null) continue
                val apply = interaction.confirm(declaring).effect as? CombatEffect.Apply ?: continue
                if (apply.battle != null) return log to hex
            }
        }
        fail("No combat on the real board rolls without a war")
    }

    /** Texts resolved in the language of the scene (that of the system running the tests). */
    private class Texts {
        var roll = ""
        var close = ""
        var hint = ""
        var next = ""
    }

    @Test
    fun backSkipsTheRollThenClosesThePopupAndThePanelKeepsTheResult() {
        val (start, hex) = aCombat()
        var log by mutableStateOf(start)
        var camera: BoardCamera? = null
        val texts = Texts()
        val dispatcher = BackDispatcher()
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                AppTheme {
                    texts.roll = stringResource(Res.string.combat_roll)
                    texts.close = stringResource(Res.string.hud_close)
                    texts.hint = stringResource(Res.string.combat_tap_to_close)
                    texts.next = stringResource(Res.string.combat_continue)
                    val cam = rememberBoardCamera(data)
                    camera = cam
                    PlayableBoard(
                        data = data,
                        log = log,
                        onLog = { log = it },
                        humanSides = setOf(start.state.activeSide),
                        modifier = Modifier.fillMaxSize(),
                        camera = cam,
                    )
                }
            }
        }) { scene ->
            var time = 0L

            fun frame() {
                time += FRAME_NANOS
                scene.render(time)
            }
            repeat(SETTLE_FRAMES) { frame() }
            camera!!.zoomToPlay(data, hex, 1f)
            repeat(SETTLE_FRAMES) { frame() }
            time = tapAt(scene, camera!!.state.toScreen(data.geometry.center(hex)), time)
            assertFalse(texts.hint in scene.labels(), "no popup before the roll")

            assertNotNull(scene.node(texts.roll), "the combat is declared").click()
            frame()
            assertTrue(log !== start, "the engine has played the combat")
            // While the dice roll: the popup, with the board and the panel out of the screen reader.
            assertNull(scene.node(texts.next), "the panel is heard under the popup")
            assertFalse(texts.close in scene.labels(), "«Close» before the dice stop")

            assertTrue(dispatcher.dispatch(), "«Back» goes to the popup")
            frame()
            frame()
            assertNotNull(scene.node(texts.close), "«Back» stops the dice on the result")
            assertEquals(1, liveRegions(scene), "the result is read out once")

            assertTrue(dispatcher.dispatch(), "a second «Back» goes to the popup too")
            repeat(SETTLE_FRAMES) { frame() }
            assertFalse(texts.hint in scene.labels(), "the popup is closed")
            val next = assertNotNull(scene.node(texts.next), "the panel keeps the result and its «Continue»")
            assertFalse(SemanticsProperties.Disabled in next.config, "«Continue» can be pressed")
            assertEquals(1, liveRegions(scene), "the result of the panel, now heard")
        }
    }

    private fun assertNull(
        value: Any?,
        message: String,
    ) = assertEquals(null, value, message)

    private fun liveRegions(scene: ImageComposeScene): Int =
        scene.nodes().count { SemanticsProperties.LiveRegion in it.config }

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
        const val MAX_SEED = 300L
    }
}

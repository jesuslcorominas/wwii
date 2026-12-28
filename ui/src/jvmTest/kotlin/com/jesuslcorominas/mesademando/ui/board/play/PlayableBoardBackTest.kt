package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.navigation.BackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * «Back» (system back, gesture, `Esc`) on the board in the combat phase drops the combat being put together,
 * and a game saved with an advance open proposes it again when it is loaded. [BackDispatcher.intercepts]
 * tells whether the board has a combat selected.
 */
class PlayableBoardBackTest {
    private val data = RealData.board

    /** A game in the combat phase whose last combat left an advance open. */
    private fun withAnAdvanceOpen(): PlayLog {
        val base = RealGames.atCombat(RealGames.ADVANCED)
        for (seed in 1L..MAX_SEED) {
            val log = PlayLog.of(base.context, base.state.copy(rng = RngState.seeded(seed)))
            val interaction = CombatInteraction(setOf(log.state.activeSide))
            for (hex in CombatOptions.targets(log.context, log.state)) {
                val declaring = interaction.tap(log, CombatSelection.None, hex, true).selection
                if (declaring !is CombatSelection.Declaring || declaring.legal == null) continue
                val after = (log.apply(declaring.action) as PlayLog.Step.Applied).log
                if (after.state.combat.pendingAdvance != null) return after
            }
        }
        fail("No combat on the real board leaves an advance open")
    }

    /** [log] saved and loaded again. */
    private fun reloaded(log: PlayLog): PlayLog {
        val game = GameJson.decodeSavedGame(GameJson.encodeSavedGame(log.saved))
        return PlayLog.of(log.context, game.initial, game.actions)
    }

    @Test
    fun aCombatFoughtIsLoadedWithItsRollAndItsAdvance() {
        val fought = withAnAdvanceOpen()

        val loaded = reloaded(fought)

        assertEquals(fought.events, loaded.events, "the same dice")
        assertEquals(fought.state, loaded.state, "the advance open and the generator past the roll")
    }

    @Test
    fun aGameLoadedWithAnAdvanceOpenProposesIt() {
        val log = reloaded(withAnAdvanceOpen())
        val dispatcher = BackDispatcher()
        ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                AppTheme {
                    PlayableBoard(data, log, {}, setOf(log.state.activeSide), Modifier.fillMaxSize())
                }
            }
        }.use { scene ->
            scene.render()
            assertTrue(dispatcher.intercepts, "the advance is proposed")
            assertTrue(dispatcher.dispatch())
            scene.render()
            assertFalse(dispatcher.intercepts, "«back» declined it")
        }
    }

    @Test
    fun backDropsTheCombatBeingDeclaredAndThenGoesOn() {
        val log = RealGames.atCombat(RealGames.CLASSIC)
        val target = CombatOptions.targets(log.context, log.state).first()
        val dispatcher = BackDispatcher()
        var camera: BoardCamera? = null
        var logs = 0
        ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                AppTheme {
                    val cam = rememberBoardCamera(data)
                    camera = cam
                    PlayableBoard(
                        data = data,
                        log = log,
                        onLog = { logs++ },
                        humanSides = setOf(log.state.activeSide),
                        modifier = Modifier.fillMaxSize(),
                        camera = cam,
                    )
                }
            }
        }.use { scene ->
            var time = 0L

            fun frames(count: Int) =
                repeat(count) {
                    time += FRAME_NANOS
                    scene.render(time)
                }

            frames(SETTLE_FRAMES)
            camera!!.zoomToPlay(data, target, 1f)
            frames(SETTLE_FRAMES)
            assertFalse(dispatcher.intercepts, "with nothing selected, «back» goes to the game")

            val point: Offset = camera!!.state.toScreen(data.geometry.center(target))
            scene.sendPointerEvent(PointerEventType.Move, point, timeMillis = time / NANOS_PER_MILLI)
            scene.sendPointerEvent(PointerEventType.Press, point, timeMillis = time / NANOS_PER_MILLI)
            frames(1)
            scene.sendPointerEvent(PointerEventType.Release, point, timeMillis = time / NANOS_PER_MILLI)
            // Past the wait for a second tap, in real time.
            repeat(SETTLE_FRAMES) {
                Thread.sleep(TAP_WAIT_MILLIS)
                frames(1)
            }
            assertTrue(dispatcher.intercepts, "a combat being declared takes «back»")

            assertTrue(dispatcher.dispatch())
            frames(SETTLE_FRAMES)
            assertFalse(dispatcher.intercepts, "«back» dropped the declaration")
            assertEquals(0, logs, "nothing was played")
        }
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

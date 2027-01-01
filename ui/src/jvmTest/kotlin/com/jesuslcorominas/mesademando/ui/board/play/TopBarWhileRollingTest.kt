package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.board.zoomToPlay
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.game.hud.HudModel
import com.jesuslcorominas.mesademando.ui.game.hud.SideCount
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_roll
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The top bar of the board, like the map, shows the game as it was before a combat while its dice roll (the engine
 * has already played it): the counters of each side change only once the dice stop.
 */
class TopBarWhileRollingTest {
    private val data = RealData.board

    /** A game in the combat phase and the hex of a combat that eliminates a defender, rolled without a war to declare. */
    private fun aCombatThatEliminates(): Pair<PlayLog, HexCoord> {
        val base = RealGames.atCombat(RealGames.CLASSIC)
        for (seed in 1L..MAX_SEED) {
            val log = PlayLog.of(base.context, base.state.copy(rng = RngState.seeded(seed)))
            val interaction = CombatInteraction(setOf(log.state.activeSide))
            for (hex in CombatOptions.targets(log.context, log.state)) {
                val declaring = interaction.tap(log, CombatSelection.None, hex, true).selection
                if (declaring !is CombatSelection.Declaring || declaring.legal == null) continue
                val apply = interaction.confirm(declaring).effect as? CombatEffect.Apply ?: continue
                val battle = apply.battle ?: continue
                val step = log.apply(apply.action) as? PlayLog.Step.Applied ?: continue
                val defenders = battle.defenders.map { it.id }.toSet()
                val eliminates =
                    step.events.filterIsInstance<CombatEvent.CounterEliminated>().any { it.counter in defenders }
                if (eliminates && counters(log.state) != counters(step.log.state)) return log to hex
            }
        }
        fail("No combat on the real board eliminates a defender")
    }

    private fun counters(state: GameState): List<SideCount> =
        HudModel.of(data.context, state, Side.entries, setOf(state.activeSide)).counters

    @Test
    fun theCountersOfTheBarChangeOnlyOnceTheDiceStop() {
        val (start, hex) = aCombatThatEliminates()
        val before = counters(start.state)
        var log by mutableStateOf(start)
        var shown: GameState? = null
        var camera: BoardCamera? = null
        // In the language the scene resolves (that of the system running the tests), not a text written here.
        var roll: String? = null
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            AppTheme {
                roll = stringResource(Res.string.combat_roll)
                val cam = rememberBoardCamera(data)
                camera = cam
                PlayableBoard(
                    data = data,
                    log = log,
                    onLog = { log = it },
                    humanSides = setOf(start.state.activeSide),
                    modifier = Modifier.fillMaxSize(),
                    camera = cam,
                    topBar = { _, state -> shown = state },
                )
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

            assertNotNull(scene.node(roll!!), "the combat is declared").click()
            frame()
            assertTrue(log !== start, "the engine has played the combat")
            val after = counters(log.state)
            assertNotEquals(before, after, "the combat eliminates a counter")

            // Frame by frame, until the dice stop: the bar keeps the counters of before the combat all along.
            var rolling = 0
            while (shown != log.state && rolling < MAX_ROLL_FRAMES) {
                assertEquals(before, counters(shown!!), "while the dice roll, frame $rolling")
                rolling++
                frame()
            }
            assertTrue(rolling > 0, "the dice rolled for some frames")
            assertEquals(after, counters(shown!!), "once the dice stop")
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
        const val MAX_SEED = 300L
        const val MAX_ROLL_FRAMES = 200
    }
}

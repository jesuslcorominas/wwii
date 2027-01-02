package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The popup of the roll on the real board: it opens when the player rolls, «Back» (system back, gesture, `Esc`) or
 * the keyboard skip the roll and then close it, the keyboard focus stays in it, the screen reader hears the result
 * once, and the panel keeps it after. The combats of the other sides open no popup.
 */
@OptIn(InternalComposeUiApi::class)
class DicePopupBoardTest {
    private val data = RealData.board

    /** A game in the combat phase, the hex of a combat that rolls with no war to declare, and the action of it. */
    private class Combat(
        val log: PlayLog,
        val hex: HexCoord,
        val action: GameAction,
    )

    private fun aCombat(): Combat {
        val base = RealGames.atCombat(RealGames.CLASSIC)
        for (seed in 1L..MAX_SEED) {
            val log = PlayLog.of(base.context, base.state.copy(rng = RngState.seeded(seed)))
            val interaction = CombatInteraction(setOf(log.state.activeSide))
            for (hex in CombatOptions.targets(log.context, log.state)) {
                val declaring = interaction.tap(log, CombatSelection.None, hex, true).selection
                if (declaring !is CombatSelection.Declaring || declaring.legal == null) continue
                val apply = interaction.confirm(declaring).effect as? CombatEffect.Apply ?: continue
                if (apply.battle != null) return Combat(log, hex, apply.action)
            }
        }
        fail("No combat on the real board rolls without a war")
    }

    /** The board of [start] played by [humanSides], with the texts in the language of the scene. */
    private class Board(
        val scene: ImageComposeScene,
        val dispatcher: BackDispatcher,
        val texts: Texts,
        val camera: () -> BoardCamera,
        val log: () -> PlayLog,
        val setLog: (PlayLog) -> Unit,
    ) {
        var time = 0L

        fun frame() {
            time += FRAME_NANOS
            scene.render(time)
        }

        fun press(key: Key) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            frame()
        }
    }

    /** Texts resolved in the language of the scene (that of the system running the tests). */
    private class Texts {
        var roll = ""
        var close = ""
        var hint = ""
        var next = ""
    }

    private fun onBoard(
        start: PlayLog,
        humanSides: Set<Side>,
        body: suspend (Board) -> Unit,
    ) {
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
                        humanSides = humanSides,
                        modifier = Modifier.fillMaxSize(),
                        camera = cam,
                    )
                }
            }
        }) { scene ->
            val board = Board(scene, dispatcher, texts, { camera!! }, { log }, { log = it })
            repeat(SETTLE_FRAMES) { board.frame() }
            body(board)
        }
    }

    /** Declares the combat at [hex] and presses «Roll»: the dice start rolling. */
    private suspend fun Board.roll(
        start: PlayLog,
        hex: HexCoord,
    ) {
        camera().zoomToPlay(data, hex, 1f)
        repeat(SETTLE_FRAMES) { frame() }
        time = tapAt(scene, camera().state.toScreen(data.geometry.center(hex)), time)
        assertFalse(texts.hint in scene.labels(), "no popup before the roll")
        assertNotNull(scene.node(texts.roll), "the combat is declared").click()
        frame()
        assertTrue(log() !== start, "the engine has played the combat")
    }

    @Test
    fun backSkipsTheRollThenClosesThePopupAndThePanelKeepsTheResult() {
        val combat = aCombat()
        onBoard(combat.log, setOf(combat.log.state.activeSide)) { board ->
            board.roll(combat.log, combat.hex)
            val scene = board.scene
            // While the dice roll: the popup, with the board and the panel out of the screen reader.
            assertNull(scene.node(board.texts.next), "the panel is heard under the popup")
            assertFalse(board.texts.close in scene.labels(), "«Close» before the dice stop")

            assertTrue(board.dispatcher.dispatch(), "«Back» goes to the popup")
            board.frame()
            board.frame()
            assertNotNull(scene.node(board.texts.close), "«Back» stops the dice on the result")
            assertEquals(1, liveRegions(scene), "the result is read out once")

            assertTrue(board.dispatcher.dispatch(), "a second «Back» goes to the popup too")
            repeat(SETTLE_FRAMES) { board.frame() }
            assertFalse(board.texts.hint in scene.labels(), "the popup is closed")
            val next = assertNotNull(scene.node(board.texts.next), "the panel keeps the result and its «Continue»")
            assertFalse(SemanticsProperties.Disabled in next.config, "«Continue» can be pressed")
            assertEquals(1, liveRegions(scene), "the result of the panel, now heard")
        }
    }

    /** Tab does not take the focus out of the popup, to the controls of the board and the panel under the veil. */
    @Test
    fun theKeyboardSkipsAndClosesThePopupAndTabStaysInIt() {
        val combat = aCombat()
        onBoard(combat.log, setOf(combat.log.state.activeSide)) { board ->
            board.roll(combat.log, combat.hex)
            val played = board.log()
            // The effects of the frame (the popup asks for the focus) run once the scene lets the thread go.
            delay(TAP_WAIT_MILLIS)
            board.frame()
            assertFocusInPopup(board.scene, "when it opens")
            board.press(Key.Enter)
            board.frame()
            assertNotNull(board.scene.node(board.texts.close), "Enter stops the dice on the result")

            repeat(TABS) { tab ->
                board.press(Key.Tab)
                assertFocusInPopup(board.scene, "after Tab ${tab + 1}")
            }
            board.press(Key.Enter)
            repeat(SETTLE_FRAMES) { board.frame() }
            assertFalse(board.texts.hint in board.scene.labels(), "Enter, after some Tabs, closes the popup")
            assertTrue(board.log() === played, "nothing under the veil was pressed")
            assertNotNull(board.scene.node(board.texts.next), "the panel still shows the result")
        }
    }

    /** A combat the device does not play (the turn of the AI, the replay of the turn of the others): no popup. */
    @Test
    fun theCombatsOfTheOtherSidesOpenNoPopup() {
        val combat = aCombat()
        onBoard(combat.log, emptySet()) { board ->
            val step = combat.log.apply(combat.action) as PlayLog.Step.Applied
            board.setLog(step.log)
            repeat(SETTLE_FRAMES) { board.frame() }
            val labels = board.scene.labels()
            assertFalse(board.texts.hint in labels || board.texts.close in labels, "$labels")
            assertEquals(0, liveRegions(board.scene), "nothing is read out as a result")
        }
    }

    /** Some node has the keyboard focus, and every one that has it is the popup or inside it. */
    private fun assertFocusInPopup(
        scene: ImageComposeScene,
        moment: String,
    ) {
        val focused = scene.nodes(merged = false).filter { it.config.getOrNull(SemanticsProperties.Focused) == true }
        assertTrue(focused.isNotEmpty(), "nothing has the focus $moment")
        for (node in focused) {
            val inPopup =
                generateSequence(node) { it.parent }
                    .any { it.config.getOrNull(SemanticsProperties.TestTag) == DICE_POPUP_TEST_TAG }
            assertTrue(inPopup, "the focus left the popup $moment: ${node.labels}")
        }
    }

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
        const val TABS = 6
    }
}

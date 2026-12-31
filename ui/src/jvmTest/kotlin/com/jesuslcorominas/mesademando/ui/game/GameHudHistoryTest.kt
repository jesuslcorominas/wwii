package com.jesuslcorominas.mesademando.ui.game

import androidx.compose.material3.Text
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.AiTurn
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardCamera
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.GameHistory
import com.jesuslcorominas.mesademando.ui.board.play.HistoryLine
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.historyLineText
import com.jesuslcorominas.mesademando.ui.board.rememberBoardCamera
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.game.hud.HudPanel
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settle
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Tapping a line of the history on the game screen takes the map to where it happened. */
class GameHudHistoryTest {
    private val session by lazy { NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 21) }
    private val data: BoardData by lazy { runBlocking { BoardData.forGame(session.context) { RealData.read(it) } } }

    /** The game deployed and played by the AI for every side, one turn of a side at a time, until [done]. */
    private fun played(done: (PlayLog) -> Boolean): PlayLog {
        val context = session.context
        val start = AutoDeployment.deploy(context, session.initialState)
        val player = HeuristicAi(AiProfiles.NORMAL)
        val actions = ArrayList<GameAction>()
        var state = start
        while (!state.isOver && !done(PlayLog.of(context, start, actions))) {
            val turn = AiTurn.playTurn(player, context, state)
            if (turn.actions.isEmpty()) break
            actions += turn.actions
            state = turn.state
        }
        return PlayLog.of(context, start, actions)
    }

    /**
     * [log] past the phases that take placements, which show their own panel: what is left to place goes where
     * the automatic deployment puts it, as a person could do it.
     */
    private fun toBoard(log: PlayLog): PlayLog {
        var current = log
        while (!current.state.isOver && PlacementPhase.of(current.context, current.state) != null) {
            for (place in AutoDeployment.placeActive(current.context, current.state)) {
                current = (current.apply(place) as? PlayLog.Step.Applied)?.log ?: current
            }
            current = (PhaseAdvance.advance(current) as PhaseAdvance.Outcome.Advanced).log
        }
        return current
    }

    /** The turn back to a side of the person after the others played, up to the board. */
    private val back: PlayLog by lazy {
        val local = session.yourSides
        toBoard(
            played { log ->
                log.state.activeSide in local && log.actions.lastOrNull()?.let { it.side !in local } == true
            },
        )
    }

    /** A whole turn played, and the next one up to the board. */
    private val log: PlayLog by lazy { toBoard(played { it.state.turn > 1 }) }

    @Test
    fun `tapping a move takes the map to it`() {
        // The first move of the two turns the history opens by itself: near the top of the list.
        val line =
            GameHistory
                .of(log)
                .takeLast(2)
                .flatMap { turn -> turn.blocks.flatMap { it.lines } }
                .filterIsInstance<HistoryLine.Moved>()
                .first()
        val text =
            composed(
                AppLanguage.SPANISH,
                content = { Text(historyLineText(log.context, line)) },
            ) { it.labels() }.single()
        val settings =
            SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = AppLanguage.SPANISH) } }
        var camera: BoardCamera? = null
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) {
                AppTheme {
                    val cam = rememberBoardCamera(data)
                    camera = cam
                    GameHud(data, session, log, HudPanel.History, camera = cam, compute = Dispatchers.Unconfined) {}
                }
            }
        }) { scene ->
            scene.settle()
            val before = assertNotNull(camera).state
            assertNotNull(scene.node(text), "the line is on screen").click()
            scene.settle()
            assertNotEquals(before, camera!!.state, "the map moved")
            // Moved by hand and tapped again, the line takes the map back.
            val onLine = camera!!.state
            camera!!.centreOn(data.geometry.center(line.from) + Offset(FAR_PX, FAR_PX), camera!!.hexPx)
            scene.settle()
            assertNotEquals(onLine, camera!!.state, "moved away")
            assertNotNull(scene.node(text)).click()
            scene.settle()
            assertEquals(onLine, camera!!.state, "back on the line")
        }
    }

    @Test
    fun `the turn of the others stays until it is closed and opens the history`() {
        val settings =
            SettingsRepository(InMemoryKeyValueStore()).apply { update { it.copy(language = AppLanguage.SPANISH) } }
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) {
                AppTheme { GameHud(data, session, back, compute = Dispatchers.Unconfined) {} }
            }
        }) { scene ->
            var time = frames(scene, 0L)
            assertTrue(TITLE in scene.labels(), "the card is there when the turn comes back")
            time = frames(scene, time, LONG_WAIT_SECONDS * NANOS_PER_SECOND)
            assertTrue(TITLE in scene.labels(), "it does not close by itself")

            assertNotNull(scene.node("Ver detalle")).click()
            time = frames(scene, time)
            assertTrue("Historial" in scene.labels(), "the detail is the history")
            assertNotNull(scene.node("Cerrar")).click()
            time = frames(scene, time)
            assertTrue(TITLE in scene.labels(), "back in the summary, the card is still there")

            assertNotNull(scene.node("Cerrar")).click()
            frames(scene, time)
            assertFalse(TITLE in scene.labels(), "closed, it goes away")
        }
    }

    /** Phones in portrait, where the panel under the map is short: the smallest ones and the one of the tests on a device. */
    @Test
    fun `on a phone in portrait the card keeps both buttons in sight`() {
        for ((widthDp, heightDp) in PHONES) {
            for (scale in listOf(100, 130)) {
                val look = "$widthDp x $heightDp dp at $scale %"
                val settings =
                    SettingsRepository(InMemoryKeyValueStore()).apply {
                        update { it.copy(language = AppLanguage.SPANISH, textScalePercent = scale) }
                    }
                val height = heightDp * PHONE_DENSITY
                onScene((widthDp * PHONE_DENSITY).toInt(), height.toInt(), Density(PHONE_DENSITY), content = {
                    SettingsHost(settings) {
                        AppTheme { GameHud(data, session, back, compute = Dispatchers.Unconfined) {} }
                    }
                }) { scene ->
                    frames(scene, 0L)
                    for (button in listOf("Cerrar", "Ver detalle", "Repetir en el mapa")) {
                        val node = assertNotNull(scene.node(button), "$button, $look")
                        val bounds = node.boundsInRoot
                        assertTrue(
                            bounds.height > 0f && bounds.top >= 0f && bounds.bottom <= height,
                            "$button in sight, $look: $bounds",
                        )
                        assertTrue(node.layoutBounds.height <= bounds.height + 1f, "$button not clipped, $look")
                    }
                }
            }
        }
    }

    /** Frames of [scene] from [start] for [length] of its clock, always forward; the time it ends at. */
    private fun frames(
        scene: ImageComposeScene,
        start: Long,
        length: Long = SETTLE_NANOS,
    ): Long {
        val step = length / FRAMES
        var time = start
        repeat(FRAMES) {
            time += step
            scene.render(time).close()
        }
        return time
    }

    private companion object {
        const val WIDTH = 1280
        const val HEIGHT = 800
        const val TITLE = "Desde tu último turno"
        const val PHONE_DENSITY = 2f

        /** Far enough on the board to leave any line out of sight. */
        const val FAR_PX = 2_000f

        /** Width and height in dp. */
        val PHONES = listOf(360 to 640, 360 to 740, 393 to 807)

        /** A minute of the clock of the scene: a long while for a person. */
        const val LONG_WAIT_SECONDS = 60
        const val NANOS_PER_SECOND = 1_000_000_000L
        const val FRAMES = 10
        const val SETTLE_NANOS = 1_000_000_000L
    }
}

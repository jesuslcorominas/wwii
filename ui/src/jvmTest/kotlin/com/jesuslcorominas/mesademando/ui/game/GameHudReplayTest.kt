package com.jesuslcorominas.mesademando.ui.game

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.AiTurn
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.PlacementPhase
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.OtherTurnPace
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The turn of the others played again on the map, from its card: it can be paused, moved on and closed. */
class GameHudReplayTest {
    private val library by lazy { GameLibrary.of(TestData.documents()) }
    private val session by lazy { NewGameModel.initial(library).start(seed = 21) }
    private val data: BoardData by lazy { runBlocking { BoardData.forGame(session.context) { RealData.read(it) } } }

    /** The game of [session] played by the AI for every side, a turn of a side at a time, until [done]. */
    private fun played(
        session: GameSession,
        done: (PlayLog) -> Boolean,
    ): PlayLog {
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

    /** [log] past the phases that take placements, as a person could leave them. */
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

    /** The turn back to a side played on the device after the others played, up to the board. */
    private fun back(session: GameSession): PlayLog {
        val local = session.yourSides
        return toBoard(
            played(session) { log ->
                log.state.activeSide in local && log.actions.lastOrNull()?.let { it.side !in local } == true
            },
        )
    }

    private val log: PlayLog by lazy { back(session) }

    private fun settings(
        language: AppLanguage = AppLanguage.SPANISH,
        scale: Int = 100,
    ) = SettingsRepository(InMemoryKeyValueStore()).apply {
        // Step by step and with no animations: the test moves the replay on, never the clock.
        update {
            it.copy(
                language = language,
                textScalePercent = scale,
                animations = AnimationLevel.NONE,
                otherTurnPace = OtherTurnPace.STEP,
            )
        }
    }

    @Test
    fun `the replay goes step by step, pauses and closes without touching the game`() {
        val played = ArrayList<PlayLog>()
        val settings = settings()
        applyAppLocale("es")
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) {
                AppTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) { played += it } }
            }
        }) { scene ->
            var time = frames(scene, 0L)
            assertNotNull(scene.node(OPEN), "the card offers the replay").click()
            time = frames(scene, time)
            assertTrue(TITLE in scene.labels(), "the replay takes the panel: ${scene.labels()}")
            // Stopped on the first action that marks the map: the ones that mark nothing do not stop.
            val (first, total) = progress(scene)
            assertTrue(first in 1 until total, "on its first stop: $first of $total")

            assertNotNull(scene.node(NEXT)).click()
            time = frames(scene, time)
            val second = progress(scene).first
            assertTrue(second > first, "next moves it on")

            assertNotNull(scene.node("Pausa")).click()
            time = frames(scene, time)
            assertTrue("Seguir" in scene.labels(), "paused, it offers to resume")
            assertNotNull(scene.node(NEXT)).click()
            time = frames(scene, time)
            val third = progress(scene).first
            assertTrue(third > second, "next moves it on, also paused")
            time = frames(scene, time, LONG_NANOS)
            assertEquals(third, progress(scene).first, "and it stays there")

            assertNotNull(scene.node("Cerrar")).click()
            frames(scene, time)
            assertFalse(TITLE in scene.labels(), "closed")
            assertTrue(CARD in scene.labels(), "back to the card")
        }
        assertEquals(emptyList(), played, "nothing reached the game")
    }

    @Test
    fun `at the slow pace with full animations a pause holds the replay where it is`() {
        val settings =
            SettingsRepository(InMemoryKeyValueStore()).apply {
                update { it.copy(language = AppLanguage.SPANISH, otherTurnPace = OtherTurnPace.SLOW) }
            }
        applyAppLocale("es")
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) { AppTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) {} } }
        }) { scene ->
            var time = frames(scene, 0L)
            assertNotNull(scene.node(OPEN)).click()
            time = live(scene, time, SLOW_SHOWN_MILLIS)
            val before = progress(scene).first
            assertTrue(before > 1, "it goes on by itself: $before")
            assertNotNull(scene.node("Pausa")).click()
            time = live(scene, time, FRAME_MILLIS)
            assertTrue("Seguir" in scene.labels(), "paused: ${scene.labels()}")
            val paused = progress(scene).first
            live(scene, time, SLOW_SHOWN_MILLIS)
            assertEquals(paused, progress(scene).first, "held while paused")
            assertTrue(paused >= before, "not started again: $before, then $paused")
        }
    }

    @Test
    fun `paused step by step, a change of pace and resume go on at the new pace`() {
        // A step waits for «next»; paused, the pace goes to slow; resumed, it goes on with no «next».
        val settings = settings()
        applyAppLocale("es")
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) { AppTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) {} } }
        }) { scene ->
            var time = frames(scene, 0L)
            assertNotNull(scene.node(OPEN)).click()
            time = frames(scene, time)
            val waiting = progress(scene).first
            assertNotNull(scene.node("Pausa")).click()
            time = live(scene, time, FRAME_MILLIS * 4)
            settings.update { it.copy(otherTurnPace = OtherTurnPace.SLOW) }
            time = live(scene, time, SLOW_SHOWN_MILLIS)
            assertEquals(waiting, progress(scene).first, "paused, the change of pace does not move it on")
            assertNotNull(scene.node("Seguir")).click()
            live(scene, time, SLOW_SHOWN_MILLIS)
            assertTrue(progress(scene).first > waiting + 1, "resumed, it goes on by itself at the slow pace")
        }
    }

    @Test
    fun `going from slow to normal does not cut short the step on screen`() {
        val settings =
            SettingsRepository(InMemoryKeyValueStore()).apply {
                update {
                    it.copy(
                        language = AppLanguage.SPANISH,
                        animations = AnimationLevel.NONE,
                        otherTurnPace = OtherTurnPace.SLOW,
                    )
                }
            }
        applyAppLocale("es")
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) { AppTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) {} } }
        }) { scene ->
            var time = frames(scene, 0L)
            assertNotNull(scene.node(OPEN)).click()
            time = frames(scene, time)
            // Just as a step reaches the board, which stays at least a second at the slow pace.
            val first = progress(scene).first
            val end = System.currentTimeMillis() + SLOW_SHOWN_MILLIS
            while (progress(scene).first == first && System.currentTimeMillis() < end) {
                time = live(scene, time, FRAME_MILLIS)
            }
            val shown = progress(scene).first
            assertTrue(shown > first, "the slow pace moves it on")
            settings.update { it.copy(otherTurnPace = OtherTurnPace.NORMAL) }
            time = live(scene, time, SHORT_LOOK_MILLIS)
            assertEquals(shown, progress(scene).first, "the step on screen is not cut short")
            settings.update { it.copy(otherTurnPace = OtherTurnPace.SLOW) }
            live(scene, time, SHORT_LOOK_MILLIS)
            assertEquals(shown, progress(scene).first, "nor going back to slow")
        }
    }

    @Test
    fun `at its end it can be played again`() {
        val settings = settings()
        applyAppLocale("es")
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) { AppTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) {} } }
        }) { scene ->
            var time = frames(scene, 0L)
            assertNotNull(scene.node(OPEN)).click()
            time = frames(scene, time)
            val first = progress(scene).first
            var presses = 0
            while ("Repetir de nuevo" !in scene.labels() && presses < MAX_PRESSES) {
                scene.node(NEXT)?.click()
                time = frames(scene, time, STEP_NANOS)
                presses++
            }
            assertTrue("Fin de la repetición" in scene.labels(), "at the end after $presses presses")
            assertEquals(progress(scene).second, progress(scene).first)
            assertNotNull(scene.node("Repetir de nuevo")).click()
            frames(scene, time)
            assertEquals(first, progress(scene).first, "from the start again")
        }
    }

    @Test
    fun `it replays the turn of another person on the device the same`() {
        // Two people on one device, and the AI for the rest.
        val hotseat =
            NewGameModel
                .initial(library)
                .selectSeat(library.setups.first().sides[1], Seat.Player(2))
                .start(seed = 21)
        val board = runBlocking { BoardData.forGame(hotseat.context) { RealData.read(it) } }
        val back = back(hotseat)
        val settings = settings()
        applyAppLocale("es")
        onScene(WIDTH, HEIGHT, Density(1f), content = {
            SettingsHost(settings) { AppTheme { GameHud(board, hotseat, back, compute = Dispatchers.Unconfined) {} } }
        }) { scene ->
            var time = frames(scene, 0L)
            assertNotNull(scene.node(OPEN), "the card offers the replay").click()
            time = frames(scene, time)
            assertTrue(TITLE in scene.labels())
            val first = progress(scene).first
            assertNotNull(scene.node(NEXT)).click()
            frames(scene, time)
            assertTrue(progress(scene).first > first)
        }
    }

    /** Phones in portrait at both text sizes and in both languages: every control in sight, no text cut. */
    @Test
    fun `on a phone in portrait the replay keeps its controls in sight`() {
        val texts =
            mapOf(
                AppLanguage.SPANISH to listOf(OPEN, "Cerrar", "Pausa", NEXT, "Ritmo: Paso a paso ▾"),
                AppLanguage.ENGLISH to listOf("Replay on the map", "Close", "Pause", "Next", "Pace: Step by step ▾"),
            )
        for ((language, labels) in texts) {
            for ((widthDp, heightDp) in PHONES) {
                for (scale in listOf(100, 130)) {
                    val look = "$language, $widthDp x $heightDp dp at $scale %"
                    val settings = settings(language, scale)
                    applyAppLocale(language.code!!)
                    val height = heightDp * PHONE_DENSITY
                    onScene((widthDp * PHONE_DENSITY).toInt(), height.toInt(), Density(PHONE_DENSITY), content = {
                        SettingsHost(settings) {
                            AppTheme { GameHud(data, session, log, compute = Dispatchers.Unconfined) {} }
                        }
                    }) { scene ->
                        var time = frames(scene, 0L)
                        assertNotNull(scene.node(labels[0]), "$look: ${scene.labels()}").click()
                        time = frames(scene, time)
                        frames(scene, time)
                        // The controls of the foot are always in sight.
                        for (label in labels.subList(1, 4)) {
                            val node = assertNotNull(scene.node(label), "$label, $look: ${scene.labels()}")
                            val bounds = node.boundsInRoot
                            assertTrue(
                                bounds.height >= AppSpacing.touchTarget.value * PHONE_DENSITY - 1f &&
                                    bounds.top >= 0f &&
                                    bounds.bottom <= height,
                                "$label in sight and big enough, $look: $bounds",
                            )
                            assertTrue(node.layoutBounds.height <= bounds.height + 1f, "$label not clipped, $look")
                        }
                        // The pace is at the top of the panel: whole, never scrolled under the foot.
                        val pace = assertNotNull(scene.node(labels[4]), "the pace, $look")
                        assertTrue(pace.layoutBounds.height <= pace.boundsInRoot.height + 1f, "the pace whole, $look")
                        assertEquals(emptyList(), scene.cutTexts().filter { it in labels }, look)
                    }
                }
            }
        }
    }

    /** The step on the board and the steps of the replay, as «3 de 12» says them. */
    private fun progress(scene: ImageComposeScene): Pair<Int, Int> {
        val label = assertNotNull(scene.labels().firstOrNull { PROGRESS.matches(it) }, "progress in ${scene.labels()}")
        val (done, total) = PROGRESS.find(label)!!.destructured
        return done.toInt() to total.toInt()
    }

    /** Frames of [scene] for [millis] of real time, the waits of a replay being real; the time of its clock then. */
    private suspend fun live(
        scene: ImageComposeScene,
        start: Long,
        millis: Long,
    ): Long {
        var time = start
        val end = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < end) {
            time += FRAME_MILLIS * NANOS_PER_MILLI
            scene.render(time).close()
            delay(FRAME_MILLIS)
        }
        return time
    }

    /** Frames of [scene] from [start] for [length] of its clock; the time it ends at. */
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
        const val TITLE = "Repetición"
        const val CARD = "Desde tu último turno"
        const val OPEN = "Repetir en el mapa"
        const val NEXT = "Siguiente"
        const val PHONE_DENSITY = 2f
        val PHONES = listOf(360 to 640, 360 to 740)
        val PROGRESS = Regex("""^(\d+) de (\d+)$""")
        const val MAX_PRESSES = 400
        const val FRAMES = 10
        const val SETTLE_NANOS = 1_000_000_000L
        const val STEP_NANOS = 100_000_000L
        const val LONG_NANOS = 10_000_000_000L
        const val FRAME_MILLIS = 16L
        const val NANOS_PER_MILLI = 1_000_000L

        /** Long enough at the slow pace for a few steps. */
        const val SLOW_SHOWN_MILLIS = 3_500L

        /** Well under the second a step stays at the slow pace. */
        const val SHORT_LOOK_MILLIS = 300L
    }
}

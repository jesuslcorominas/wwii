package com.jesuslcorominas.mesademando.ui.tutorial

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.AppContent
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.play.BOARD_TEST_TAG
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.navigation.Destination
import com.jesuslcorominas.mesademando.ui.navigation.Navigator
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.back
import com.jesuslcorominas.mesademando.ui.resources.game_exit
import com.jesuslcorominas.mesademando.ui.resources.game_menu
import com.jesuslcorominas.mesademando.ui.resources.game_save
import com.jesuslcorominas.mesademando.ui.resources.phase_pending_unmoved
import com.jesuslcorominas.mesademando.ui.resources.place_automatic
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_sides
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_turn
import com.jesuslcorominas.mesademando.ui.resources.rb_help_see_rule
import com.jesuslcorominas.mesademando.ui.resources.rb_menu_entry
import com.jesuslcorominas.mesademando.ui.resources.tut_card_label
import com.jesuslcorominas.mesademando.ui.resources.tut_exit
import com.jesuslcorominas.mesademando.ui.resources.tut_finish
import com.jesuslcorominas.mesademando.ui.resources.tut_next
import com.jesuslcorominas.mesademando.ui.resources.tut_step_of
import com.jesuslcorominas.mesademando.ui.saves.InMemorySaveStorage
import com.jesuslcorominas.mesademando.ui.saves.SavedGames
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.tagged
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import java.awt.EventQueue
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The tutorial played on its screen, with the real definition. */
class TutorialGameTest {
    private val library by lazy { GameLibrary.of(TestData.documents()) }
    private val tutorial by lazy { TutorialDefinition.decode(TutorialFiles.real()).resolve(library) }

    private fun text(
        resource: StringResource,
        vararg args: Any,
    ): String = runBlocking { getString(resource, *args) }

    private fun step(number: Int) = text(Res.string.tut_step_of, number, TutorialScript.steps.size)

    /** The app on a new game of the tutorial, in a wide window. */
    private inner class App(
        session: GameSession = tutorial.session(),
    ) {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        val saves = SavedGames(InMemorySaveStorage())
        val navigator = Navigator(Destination.Tutorial(session, tutorial))
        private var time = 0L
        lateinit var scene: ImageComposeScene

        /** Plays [body] on [UI_THREAD], which it leaves free between frames. */
        fun play(body: suspend App.() -> Unit) =
            runBlocking(UI_THREAD) {
                settings.update {
                    it.copy(
                        language = AppLanguage.SPANISH,
                        animations = AnimationLevel.NONE,
                        confirmPhaseWithPending = false,
                        confirmPhaseWithUnplaced = false,
                    )
                }
                applyAppLocale("es")
                ImageComposeScene(WIDTH, HEIGHT, Density(1f), coroutineContext = UI_THREAD) {
                    AppContent(settings, navigator, library, saves, tutorial = tutorial)
                }.use {
                    scene = it
                    body()
                }
            }

        private fun frame() {
            time += FRAME_NANOS
            scene.render(time)
        }

        /** Draws until what is written on screen stays the same for [SETTLE_FRAMES] frames. */
        suspend fun settle() {
            var last = scene.labels()
            var same = 0
            repeat(MAX_FRAMES) {
                frame()
                val now = scene.labels()
                same = if (now == last) same + 1 else 0
                if (same == SETTLE_FRAMES) return
                last = now
                delay(FRAME_WAIT_MILLIS)
            }
            error("The screen never settled: ${scene.labels()}")
        }

        suspend fun waitFor(
            what: String,
            condition: () -> Boolean,
        ) {
            repeat(MAX_FRAMES) {
                frame()
                if (condition()) return settle()
                delay(FRAME_WAIT_MILLIS)
            }
            error("Never saw $what; on screen: ${scene.labels()}")
        }

        fun shows(label: String) = scene.node(label) != null

        suspend fun press(label: String) {
            waitFor(label) { shows(label) }
            scene.node(label)!!.click()
            settle()
        }

        suspend fun waitForStep(number: Int) = waitFor(step(number)) { shows(step(number)) }

        /** The «next phase» button, when the game shows it enabled. */
        private fun phaseButton() =
            scene.nodes().firstOrNull { node ->
                node.labels.any { it.endsWith("→") } && node.config.getOrNull(SemanticsProperties.Disabled) == null
            }

        suspend fun closePhase() {
            waitFor("the phase button") { phaseButton() != null }
            phaseButton()!!.click()
            settle()
        }

        /** The person deploys and closes the deployment; the AI deploys and the turn comes back. */
        suspend fun deploy() {
            press(text(Res.string.place_automatic))
            closePhase()
            waitFor("the turn of the person") { phaseButton() != null && !shows(text(Res.string.place_automatic)) }
        }

        suspend fun waitFor(label: String) = waitFor(label) { shows(label) }

        /**
         * Whether a tap on the map at [point] changes anything written on screen. The map only takes a tap
         * once no second one has come, so it draws for longer than that wait before giving up.
         */
        suspend fun tapChanges(point: Offset): Boolean {
            val before = scene.labels()
            scene.sendPointerEvent(PointerEventType.Move, point, timeMillis = time / NANOS_PER_MILLI)
            scene.sendPointerEvent(PointerEventType.Press, point, timeMillis = time / NANOS_PER_MILLI)
            frame()
            scene.sendPointerEvent(PointerEventType.Release, point, timeMillis = time / NANOS_PER_MILLI)
            repeat(TAP_FRAMES) {
                frame()
                if (scene.labels() != before) return true
                delay(FRAME_WAIT_MILLIS)
            }
            return false
        }
    }

    @Test
    fun aNewGameOpensDeployingWithTheCardOfTheFirstStep() {
        val session = tutorial.session()
        assertEquals(setOf(tutorial.side), session.yourSides)

        App(session).play {
            waitForStep(1)

            waitFor(text(Res.string.place_automatic))
            waitFor(text(Res.string.rb_help_see_rule))
            waitFor(text(Res.string.tut_next))
            waitFor(text(Res.string.tut_exit))
        }
    }

    @Test
    fun seeRuleOpensTheChapterOfTheStepAndClosingItLeavesTheGameAsItWas() {
        App().play {
            waitForStep(1)
            for ((number, chapter) in listOf(1 to Res.string.rb_chapter_sides, 3 to Res.string.rb_chapter_turn)) {
                while (!shows(step(number))) press(text(Res.string.tut_next))
                if (number == 3) press(text(Res.string.place_automatic))
                val before = scene.labels()
                assertFalse(shows(text(chapter)))

                press(text(Res.string.rb_help_see_rule))

                waitFor(text(chapter))
                // Back from the chapter to the list, and from the list to the board.
                press(text(Res.string.back))
                press(text(Res.string.back))
                waitFor("the board as it was: $before") { scene.labels() == before }
            }
        }
    }

    @Test
    fun deployingMovesTheCardToTheNextStep() {
        App().play {
            press(text(Res.string.tut_next))
            press(text(Res.string.tut_next))
            waitForStep(3)

            deploy()

            waitForStep(4)
            assertEquals(4, settings.settings.value.tutorialFurthestStep)
        }
    }

    @Test
    fun onAPracticalStepThePhaseButtonAndTheMapStillWork() {
        App().play {
            press(text(Res.string.tut_next))
            press(text(Res.string.tut_next))
            deploy()
            press(text(Res.string.tut_next))
            waitForStep(5)
            // The reinforcements of the first turn bring nothing: on to the movement.
            closePhase()
            waitForStep(5)
            // Counted in the background: were it to arrive after a tap, it would pass for what the tap changed.
            val unmoved = runBlocking { getPluralString(Res.plurals.phase_pending_unmoved, 2, 2) }.substringAfter("2")
            waitFor("the counters still to move") { scene.labels().any { it.endsWith(unmoved) } }

            val card = scene.tagged(TUTORIAL_CARD_TEST_TAG)!!.layoutBounds
            val map = scene.tagged(BOARD_TEST_TAG)!!.layoutBounds
            val below = (card.bottom + map.bottom) / 2
            // From the middle of the map outwards: near its edges a tap may fall on nothing.
            val reached =
                (1..TAPS).sortedBy { abs(2 * it - TAPS) }.any {
                    tapChanges(Offset(map.left + map.width * it / (TAPS + 1), below))
                }
            assertTrue(reached, "no tap under the card changed anything")

            closePhase()

            waitForStep(6)
        }
    }

    @Test
    fun leavingFromTheCardSavesNothingAndEnteringAgainStartsOver() {
        App().play {
            waitForStep(1)
            val start = scene.labels()
            deploy()

            press(text(Res.string.tut_exit))

            waitFor("the main menu") { navigator.current == Destination.MainMenu }
            assertTrue(saves.list(library).isEmpty())

            navigator.openRulebook()
            waitFor("the tutorial card") { shows(text(Res.string.tut_card_label).uppercase()) }
            scene.nodes().first { text(Res.string.tut_card_label).uppercase() in it.labels }.click()
            waitForStep(1)

            assertIs<Destination.Tutorial>(navigator.current)
            waitFor("the deployment") { scene.labels() == start }
        }
    }

    @Test
    fun theGameMenuOffersNoSavingAndItsExitSavesNothing() {
        App().play {
            deploy()

            press(text(Res.string.game_menu))

            waitFor(text(Res.string.rb_menu_entry))
            assertNull(scene.node(text(Res.string.game_save)))

            press(text(Res.string.game_exit))

            waitFor("the main menu") { navigator.current == Destination.MainMenu }
            assertTrue(saves.list(library).isEmpty())
        }
    }

    @Test
    fun finishingTheLastStepTakesTheCardAwayAndTheGameGoesOn() {
        App().play {
            waitForStep(1)
            repeat(TutorialScript.steps.size - 1) { press(text(Res.string.tut_next)) }
            waitForStep(TutorialScript.steps.size)
            assertFalse(shows(text(Res.string.tut_next)))
            assertFalse(settings.settings.value.tutorialCompleted)

            press(text(Res.string.tut_finish))

            waitFor("the board without the card") { scene.tagged(TUTORIAL_CARD_TEST_TAG) == null }
            assertTrue(settings.settings.value.tutorialCompleted)
            assertEquals(TutorialScript.steps.size, settings.settings.value.tutorialFurthestStep)
            waitFor(text(Res.string.place_automatic))
            deploy()
            assertNull(scene.tagged(TUTORIAL_CARD_TEST_TAG))
            assertTrue(saves.list(library).isEmpty())
        }
    }

    @Test
    fun aFinishedGameGoesToItsEnd() {
        val session = tutorial.session()
        val state = session.initialState
        val counters =
            state.counters.mapValues { (id, location) ->
                val nation = session.context.counter(id)!!.nation
                when {
                    state.sideOf(nation) != tutorial.side -> CounterLocation.Eliminated
                    location is CounterLocation.PendingDeployment ->
                        CounterLocation.OnMap(
                            session.context.map
                                .hexesOf(location.territory)
                                .first(),
                        )
                    else -> location
                }
            }
        val finished = Victory.endOfTurn(session.context, state.copy(counters = counters)).state
        assertNotEquals(null, finished.result)

        App(session.copy(initialState = finished)).play {
            waitFor("the end of the game") { navigator.current is Destination.GameOver }

            assertTrue(saves.list(library).isEmpty())
        }
    }

    private companion object {
        /**
         * The thread the desktop app draws on. Compose changes the scene from it whatever the context of the
         * scene, and by default the scene goes on with the AI and the tiles of the map in the background: drawn
         * from any other thread, it breaks now and then.
         */
        val UI_THREAD = Executor { EventQueue.invokeLater(it) }.asCoroutineDispatcher()

        const val WIDTH = 1280
        const val HEIGHT = 800
        const val TAPS = 8
        const val SETTLE_FRAMES = 4
        const val MAX_FRAMES = 600
        const val TAP_FRAMES = 40
        const val FRAME_WAIT_MILLIS = 30L
        const val FRAME_NANOS = 100_000_000L
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

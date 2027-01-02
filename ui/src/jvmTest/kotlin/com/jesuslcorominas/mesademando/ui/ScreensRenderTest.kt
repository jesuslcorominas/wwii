package com.jesuslcorominas.mesademando.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.board.play.BOARD_TEST_TAG
import com.jesuslcorominas.mesademando.ui.game.GameMenu
import com.jesuslcorominas.mesademando.ui.navigation.Destination
import com.jesuslcorominas.mesademando.ui.navigation.Navigator
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.board_zoom_in
import com.jesuslcorominas.mesademando.ui.resources.game_menu
import com.jesuslcorominas.mesademando.ui.resources.rb_help_see_rule
import com.jesuslcorominas.mesademando.ui.resources.tut_collapse
import com.jesuslcorominas.mesademando.ui.resources.tut_exit
import com.jesuslcorominas.mesademando.ui.resources.tut_expand
import com.jesuslcorominas.mesademando.ui.resources.tut_next
import com.jesuslcorominas.mesademando.ui.resources.tut_step_of
import com.jesuslcorominas.mesademando.ui.saves.InMemorySaveStorage
import com.jesuslcorominas.mesademando.ui.saves.LoadGameContent
import com.jesuslcorominas.mesademando.ui.saves.SaveProblem
import com.jesuslcorominas.mesademando.ui.saves.SaveStatus
import com.jesuslcorominas.mesademando.ui.saves.SaveSummary
import com.jesuslcorominas.mesademando.ui.saves.SavedGames
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import com.jesuslcorominas.mesademando.ui.tutorial.TUTORIAL_CARD_TEST_TAG
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialDefinition
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialFiles
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialScript
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Renders every screen off screen, in both languages, in a phone and a wide window and with the largest
 * text: they must compose without errors and draw something. The images are left in
 * `build/reports/screenshots/` to look at them.
 */
class ScreensRenderTest {
    private val library by lazy { TestData.library() }
    private val session by lazy { NewGameModel.initial(library).start(seed = 5) }
    private val englishSession by lazy { NewGameModel.initial(library.inLanguage("en")).start(seed = 5) }
    private val outputDir = File("build/reports/screenshots").apply { mkdirs() }

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private class Window(
        val name: String,
        val widthDp: Int,
        val heightDp: Int,
        val density: Float,
    )

    private val phone = Window("phone", 390, 844, 2f)
    private val wide = Window("wide", 1280, 800, 1.5f)
    private val small = Window("small", 360, 640, 2f)

    /** A wide but low window, where the summary of a setup with a long description has to scroll. */
    private val wideLow = Window("wide-low", 900, 600, 1.5f)

    /** The test scenario alone, so «Nueva partida» opens with it chosen. */
    private val scenarioLibrary by lazy {
        GameLibrary(GameLibrary.of(TestData.withTestScenario()).setups.filter { it.setup.id == TestData.TEST_SCENARIO })
    }
    private val scenarioSession by lazy { NewGameModel.initial(scenarioLibrary).start(seed = 5) }

    private fun finishedState() =
        session.initialState.let { state ->
            val loser = session.sides.first()
            val counters =
                state.counters.mapValues { (id, location) ->
                    when {
                        state.sideOf(session.context.counter(id)!!.nation) == loser -> CounterLocation.Eliminated
                        location is CounterLocation.PendingDeployment ->
                            CounterLocation.OnMap(
                                session.context.map
                                    .hexesOf(location.territory)
                                    .first(),
                            )
                        else -> location
                    }
                }
            Victory.endOfTurn(session.context, state.copy(counters = counters)).state
        }

    private fun destinations(session: GameSession = this.session): Map<String, Destination> =
        mapOf(
            "splash" to Destination.Splash,
            "menu" to Destination.MainMenu,
            "new-game" to Destination.NewGame,
            "settings" to Destination.Settings,
            "credits" to Destination.Credits,
            "rulebook" to Destination.Rulebook,
            "game" to Destination.Game(session, SAVE_ID),
            "game-over" to Destination.GameOver(session, finishedState()),
            "menu-with-saves" to Destination.MainMenu,
            "saved-games" to Destination.SavedGames,
            "load-game-failed" to Destination.LoadGame(BROKEN_ID),
        )

    /** Two saved games: one that loads and one that does not, so every kind of row is drawn. */
    private fun savedGames(): SavedGames {
        val storage = InMemorySaveStorage()
        val saves = SavedGames(storage)
        saves.save(SAVE_ID, session, SavedGame(session.initialState, emptyList()), session.initialState)
        storage.write(BROKEN_ID + ".save", "damaged")
        return saves
    }

    private fun render(
        name: String,
        destination: Destination,
        window: Window,
        language: AppLanguage,
        textScalePercent: Int = 100,
        withSaves: Boolean = name.contains("saves") || name.contains("saved") || name.contains("load"),
        library: GameLibrary = this.library,
        tutorial: Tutorial? = null,
        saved: AppSettings = AppSettings(),
        drive: suspend (ImageComposeScene, draw: suspend () -> Unit) -> Unit = { _, _ -> },
    ) {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { saved.copy(language = language, textScalePercent = textScalePercent) }
        // As the launchers do, the language is set before the first composition.
        applyAppLocale(language.effectiveCode(""))
        val width = (window.widthDp * window.density).toInt()
        val height = (window.heightDp * window.density).toInt()
        onScene(width, height, Density(window.density), content = {
            AppContent(
                settings,
                Navigator(destination),
                library,
                if (withSaves) savedGames() else SavedGames(InMemorySaveStorage()),
                tutorial = tutorial,
            )
        }) { scene ->
            scene.render(0)
            // The board, the saved games, a saved game and the library licenses of the credits load off the
            // frame: give them time before the last.
            val frames =
                when (destination) {
                    Destination.Settings -> 1
                    Destination.Rulebook -> MENU_FRAMES
                    else -> BOARD_FRAMES
                }
            repeat(frames) { frame ->
                scene.render(frame * FRAME_NANOS)
                if (frames > 1) delay(FRAME_MILLIS)
            }
            var last = frames * FRAME_NANOS
            drive(scene) {
                last += FRAME_NANOS
                scene.render(last)
                delay(FRAME_MILLIS)
            }
            val image = scene.render(last + 1_000_000_000L)
            val pixels =
                image.peekPixels()?.let { map ->
                    // All over the image: a sober screen can leave a whole diagonal empty.
                    (0 until 64 * 64).map { map.getColor(it % 64 * width / 64, it / 64 * height / 64) }
                }
            assertTrue(pixels == null || pixels.toSet().size > 1, "$name draws nothing")
            val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode $name")
            outputDir.resolve("$name.png").writeBytes(png.bytes)
        }
    }

    @Test
    fun everyScreenRendersInBothLanguagesAndSizes() {
        destinations().forEach { (name, destination) ->
            render("$name-es-phone", destination, phone, AppLanguage.SPANISH)
            render("$name-es-wide", destination, wide, AppLanguage.SPANISH)
        }
        destinations(englishSession).forEach { (name, destination) ->
            render("$name-en-phone", destination, phone, AppLanguage.ENGLISH)
        }
    }

    @Test
    fun theScenarioRendersInNewGameAndOnTheBoard() {
        val scenes =
            mapOf(
                "scenario-new-game" to Destination.NewGame,
                "scenario-game" to Destination.Game(scenarioSession, SAVE_ID),
            )
        scenes.forEach { (name, destination) ->
            for (window in listOf(phone, wide, small)) {
                render("$name-es-${window.name}", destination, window, AppLanguage.SPANISH, library = scenarioLibrary)
            }
        }
    }

    /** «Nueva partida» opened on each scenario of the data, with its description, in every window. */
    @Test
    fun eachScenarioOfTheDataRendersInNewGameWithItsDescription() {
        val scenarios = library.setups.filter { it.setup.region != null }
        scenarios.forEach { playable ->
            val only = GameLibrary(listOf(playable))
            for (window in listOf(phone, wide, small, wideLow)) {
                render(
                    "${playable.setup.id}-new-game-es-${window.name}",
                    Destination.NewGame,
                    window,
                    AppLanguage.SPANISH,
                    library = only,
                )
            }
        }
    }

    /** «Reglamento y tutorial» with its card never started, half way and completed, in every window. */
    @Test
    fun theTutorialCardRendersWithEveryProgress() {
        val tutorial = TutorialDefinition.decode(TutorialFiles.real()).resolve(library)
        val progress =
            mapOf(
                "new" to AppSettings(),
                "halfway" to AppSettings(tutorialFurthestStep = 4),
                "completed" to AppSettings(tutorialFurthestStep = 9, tutorialCompleted = true),
            )
        for ((state, saved) in progress) {
            for (window in listOf(phone, wide, small)) {
                for (language in listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)) {
                    for (scale in listOf(100, AppSettings.TEXT_SCALE_RANGE.last)) {
                        render(
                            "tutorial-card-$state-${language.code}-${window.name}-$scale",
                            Destination.Rulebook,
                            window,
                            language,
                            scale,
                            tutorial = tutorial,
                            saved = saved,
                        )
                    }
                }
            }
        }
    }

    /**
     * The board of the tutorial with the card of an explanatory step and of a practical one, in every window. The
     * card stays inside the map, so it covers neither the bar, the panel nor the «next phase» button.
     */
    @Test
    fun theTutorialBoardRendersWithoutTheCardOverlappingTheHud() {
        val tutorial = TutorialDefinition.decode(TutorialFiles.real()).resolve(library)
        for (step in listOf(1, 5)) {
            for (window in listOf(phone, wide, small)) {
                for (language in listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)) {
                    for (scale in listOf(100, AppSettings.TEXT_SCALE_RANGE.last)) {
                        val name = "tutorial-board-step$step-${language.code}-${window.name}-$scale"
                        render(
                            name,
                            Destination.Tutorial(tutorial.session(), tutorial),
                            window,
                            language,
                            scale,
                            tutorial = tutorial,
                        ) { scene, draw ->
                            val next = getString(Res.string.tut_next)
                            repeat(step - 1) {
                                scene.node(next)!!.click()
                                draw()
                            }
                            draw()
                            assertCardClearOfTheHud(name, scene, window, step)
                        }
                    }
                }
            }
        }
    }

    /**
     * In the smallest window with the largest text, the folded card is a single line with its step and title that
     * leaves the zoom controls and the game menu free; opened again, it is the whole card.
     */
    @Test
    fun theFoldedTutorialCardLeavesTheMapFree() {
        val tutorial = TutorialDefinition.decode(TutorialFiles.real()).resolve(library)
        val scale = AppSettings.TEXT_SCALE_RANGE.last
        for (language in listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)) {
            val name = "tutorial-board-folded-${language.code}-${small.name}-$scale"
            render(
                name,
                Destination.Tutorial(tutorial.session(), tutorial),
                small,
                language,
                scale,
                tutorial = tutorial,
            ) { scene, draw ->
                val (collapse, expand, zoomIn, menu, next) =
                    listOf(
                        getString(Res.string.tut_collapse),
                        getString(Res.string.tut_expand),
                        getString(Res.string.board_zoom_in),
                        getString(Res.string.game_menu),
                        getString(Res.string.tut_next),
                    )
                val (label, title) =
                    listOf(
                        getString(Res.string.tut_step_of, 1, TutorialScript.steps.size),
                        getString(TutorialScript.steps[0].title),
                    )
                val fold = scene.node(collapse)!!
                assertTrue(fold.boundsInRoot.height >= MIN_TOUCH_DP * small.density - 1, "$name: the fold button")
                assertTrue(fold.boundsInRoot.width >= MIN_TOUCH_DP * small.density - 1, "$name: the fold button")
                fold.click()
                draw()

                val card = scene.tagged(TUTORIAL_CARD_TEST_TAG)!!.layoutBounds
                assertTrue(card.height <= MAX_FOLDED_DP * small.density, "$name: the folded card is ${card.height}px")
                assertTrue(scene.node(label) != null, "$name: the folded card shows $label")
                assertTrue(scene.node(title) != null, "$name: the folded card shows $title")
                assertTrue(scene.node(next) == null, "$name: the folded card hides its buttons")
                for (other in listOf(zoomIn, menu).map { scene.node(it)!! }) {
                    assertTrue(!card.overlaps(other.layoutBounds), "$name: the folded card covers ${other.labels}")
                }

                scene.node(expand)!!.click()
                draw()
                assertTrue(scene.node(next) != null, "$name: the card opens again")
                assertTrue(scene.node(collapse) != null, "$name: the card can be folded again")
            }
        }
    }

    private suspend fun assertCardClearOfTheHud(
        name: String,
        scene: ImageComposeScene,
        window: Window,
        step: Int,
    ) {
        val strings =
            listOf(
                getString(Res.string.tut_step_of, step, TutorialScript.steps.size),
                getString(Res.string.game_menu),
                getString(Res.string.tut_exit),
                getString(Res.string.rb_help_see_rule),
                getString(Res.string.tut_next),
                getString(TutorialScript.steps[step - 1].title),
            )
        val (label, menu, exit, rule, next) = strings
        val title = strings.last()
        val card = scene.tagged(TUTORIAL_CARD_TEST_TAG)!!.layoutBounds
        val map = scene.tagged(BOARD_TEST_TAG)!!.layoutBounds
        assertTrue(scene.node(label) != null, "$name shows $label")
        assertContainedIn(map, card, "$name: the card leaves the map")
        val phase = scene.nodes().first { node -> node.labels.any { it.endsWith("→") } }
        for (other in listOf(phase, scene.node(menu)!!)) {
            assertTrue(!card.overlaps(other.layoutBounds), "$name: the card covers ${other.labels}")
        }
        for (button in listOf(exit, rule, next).map { scene.node(it)!! }) {
            assertContainedIn(card, button.layoutBounds, "$name: ${button.labels} leaves the card")
            assertTrue(button.boundsInRoot.height >= MIN_TOUCH_DP * window.density - 1, "$name: ${button.labels}")
        }
        val shown = scene.nodes().first { title in it.labels }.boundsInRoot
        assertTrue(shown.height > 0, "$name: the title of the step is not in view")
        val body = scene.nodes().first { node -> node.labels.any { it.length > MIN_BODY_LENGTH } }.boundsInRoot
        assertTrue(body.height >= MIN_BODY_DP * window.density, "$name: the text of the step is not in view")
    }

    private fun assertContainedIn(
        outer: Rect,
        inner: Rect,
        message: String,
    ) {
        val inside =
            inner.left >= outer.left - 1 &&
                inner.top >= outer.top - 1 &&
                inner.right <= outer.right + 1 &&
                inner.bottom <= outer.bottom + 1
        assertTrue(inside, "$message ($inner in $outer)")
    }

    @Test
    fun screensRenderWithTheLargestText() {
        listOf("menu" to Destination.MainMenu, "new-game" to Destination.NewGame, "settings" to Destination.Settings)
            .forEach { (name, destination) ->
                render("$name-es-phone-130", destination, phone, AppLanguage.SPANISH, 130)
            }
    }

    @Test
    fun theGameMenuAndTheLoadingRender() {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        applyAppLocale(
            settings.settings.value.language
                .effectiveCode(""),
        )
        val summary =
            SaveSummary(
                SAVE_ID,
                0,
                "Europa 1939",
                "Clásico",
                3,
                18,
                listOf(session.sides.first()),
                session.sides.drop(1),
            )
        val scenes =
            mapOf<String, @Composable () -> Unit>(
                "game-menu" to {
                    Box(Modifier.fillMaxSize()) {
                        GameMenu(session, SaveStatus.Saved(0), 120_000, onSave = {}, onExit = {}, onClose = {})
                    }
                },
                "game-menu-failed" to {
                    Box(Modifier.fillMaxSize()) {
                        GameMenu(
                            session,
                            SaveStatus.Failed(SaveProblem.StorageFull),
                            0,
                            onSave = {},
                            onExit = {},
                            onClose = {},
                        )
                    }
                },
                "load-game" to { LoadGameContent(summary, problem = null, onBack = {}) },
            )
        for ((name, content) in scenes) {
            val width = (wide.widthDp * wide.density).toInt()
            val height = (wide.heightDp * wide.density).toInt()
            onScene(width, height, Density(wide.density), content = {
                SettingsHost(
                    settings,
                ) { AppTheme { Box(Modifier.fillMaxSize().background(AppColors.background)) { content() } } }
            }) { scene ->
                val image = scene.render(0)
                val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode $name")
                outputDir.resolve("$name-es-wide.png").writeBytes(png.bytes)
            }
        }
    }

    private companion object {
        const val SAVE_ID = "abcdefghijklmnop"
        const val BROKEN_ID = "brokenbrokenbrok"
        const val BOARD_FRAMES = 40
        const val MENU_FRAMES = 3
        const val FRAME_MILLIS = 100L
        const val FRAME_NANOS = FRAME_MILLIS * 1_000_000L
        const val MIN_TOUCH_DP = 44
        const val MIN_BODY_DP = 36
        const val MIN_BODY_LENGTH = 150

        /** Tallest the folded card may be: the fold button and the padding of the card. */
        const val MAX_FOLDED_DP = 64
    }
}

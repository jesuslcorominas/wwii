package com.jesuslcorominas.wwii.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.SavedGame
import com.jesuslcorominas.wwii.core.victory.Victory
import com.jesuslcorominas.wwii.ui.game.GameMenu
import com.jesuslcorominas.wwii.ui.navigation.Destination
import com.jesuslcorominas.wwii.ui.navigation.Navigator
import com.jesuslcorominas.wwii.ui.newgame.GameLibrary
import com.jesuslcorominas.wwii.ui.newgame.NewGameModel
import com.jesuslcorominas.wwii.ui.saves.InMemorySaveStorage
import com.jesuslcorominas.wwii.ui.saves.LoadGameContent
import com.jesuslcorominas.wwii.ui.saves.SaveProblem
import com.jesuslcorominas.wwii.ui.saves.SaveStatus
import com.jesuslcorominas.wwii.ui.saves.SaveSummary
import com.jesuslcorominas.wwii.ui.saves.SavedGames
import com.jesuslcorominas.wwii.ui.settings.AppLanguage
import com.jesuslcorominas.wwii.ui.settings.AppSettings
import com.jesuslcorominas.wwii.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.wwii.ui.settings.SettingsHost
import com.jesuslcorominas.wwii.ui.settings.SettingsRepository
import com.jesuslcorominas.wwii.ui.settings.applyAppLocale
import com.jesuslcorominas.wwii.ui.settings.effectiveCode
import com.jesuslcorominas.wwii.ui.theme.AppColors
import com.jesuslcorominas.wwii.ui.theme.WwiiTheme
import com.jesuslcorominas.wwii.ui.tutorial.Tutorial
import com.jesuslcorominas.wwii.ui.tutorial.TutorialDefinition
import com.jesuslcorominas.wwii.ui.tutorial.TutorialFiles
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Renders every screen off screen, in both languages, in a phone and a wide window and with the largest
 * text: they must compose without errors and draw something. The images are left in
 * `build/reports/screenshots/` to look at them.
 */
class ScreensRenderTest {
    private val library by lazy { GameLibrary.of(TestData.documents()) }
    private val session by lazy { NewGameModel.initial(library).start(seed = 5) }
    private val outputDir = File("build/reports/screenshots").apply { mkdirs() }

    private class Window(
        val name: String,
        val widthDp: Int,
        val heightDp: Int,
        val density: Float,
    )

    private val phone = Window("phone", 390, 844, 2f)
    private val wide = Window("wide", 1280, 800, 1.5f)
    private val small = Window("small", 360, 640, 2f)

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

    private fun destinations(): Map<String, Destination> =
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
    ) {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { saved.copy(language = language, textScalePercent = textScalePercent) }
        // As the launchers do, the language is set before the first composition.
        applyAppLocale(language.effectiveCode(""))
        val width = (window.widthDp * window.density).toInt()
        val height = (window.heightDp * window.density).toInt()
        ImageComposeScene(width, height, Density(window.density)) {
            AppContent(
                settings,
                Navigator(destination),
                library,
                if (withSaves) savedGames() else SavedGames(InMemorySaveStorage()),
                tutorial = tutorial,
            )
        }.use { scene ->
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
                if (frames > 1) Thread.sleep(FRAME_MILLIS)
            }
            val image = scene.render(frames * FRAME_NANOS + 1_000_000_000L)
            val pixels =
                image.peekPixels()?.let { map ->
                    (0 until 64).map {
                        map.getColor(
                            it * width / 64,
                            it * height / 64,
                        )
                    }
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
            render("$name-en-phone", destination, phone, AppLanguage.ENGLISH)
            render("$name-es-wide", destination, wide, AppLanguage.SPANISH)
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
            for (window in listOf(phone, wide, small)) {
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
            ImageComposeScene(width, height, Density(wide.density)) {
                SettingsHost(
                    settings,
                ) { WwiiTheme { Box(Modifier.fillMaxSize().background(AppColors.background)) { content() } } }
            }.use { scene ->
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
    }
}

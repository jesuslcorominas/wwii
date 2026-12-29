package com.jesuslcorominas.mesademando.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.navigation.Destination
import com.jesuslcorominas.mesademando.ui.navigation.Navigator
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.saves.InMemorySaveStorage
import com.jesuslcorominas.mesademando.ui.saves.LoadOutcome
import com.jesuslcorominas.mesademando.ui.saves.SavedGames
import com.jesuslcorominas.mesademando.ui.saves.StorageResult
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import kotlinx.coroutines.delay
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A game goes on in another language: the names are those of the new one, and nothing of the game changes. */
class LanguageChangeTest {
    private val library = TestData.library()

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    /** A game of [library] with every side played by a person and part of the first deployment done. */
    private fun game(library: GameLibrary): Pair<GameSession, PlayLog> {
        val initial = NewGameModel.initial(library)
        val session =
            initial.seats.keys
                .fold(initial) { model, side -> model.selectSeat(side, Seat.YOU) }
                .start(seed = 21)
        val start = PlayLog.of(session.context, session.initialState)
        val log =
            AutoDeployment.placeActive(session.context, start.state).take(PLACED).fold(start) { log, place ->
                (log.apply(place) as PlayLog.Step.Applied).log
            }
        return session to log
    }

    private fun saved(library: GameLibrary): InMemorySaveStorage {
        val storage = InMemorySaveStorage()
        val (session, log) = game(library)
        SavedGames(storage, now = { 0 }).save(ID, session, log.saved, log.state)
        return storage
    }

    @Test
    fun aSavedGameIsTheSameInEveryLanguage() {
        val texts =
            listOf("es", "en").map { language ->
                (saved(library.inLanguage(language)).read("$ID.save") as StorageResult.Ok).value
            }

        assertEquals(texts[0], texts[1])
        val loaded = SavedGames(saved(library)).load(ID, library.inLanguage("en"))
        val resumed = assertIs<LoadOutcome.Loaded>(loaded).game
        assertEquals(game(library).second.actions, resumed.log.actions)
        assertEquals(
            "Germany",
            resumed.log.context.catalog.nations
                .first()
                .name,
        )
    }

    @Test
    fun continuingAGameAfterChangingTheLanguageNamesEverythingInTheNewOne() {
        val (_, played) = game(library)
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { it.copy(language = AppLanguage.SPANISH) }
        applyAppLocale("es")
        val navigator = Navigator(Destination.MainMenu)
        val saves = SavedGames(saved(library))
        onScene(WIDTH, HEIGHT, Density(1f), content = { AppContent(settings, navigator, library, saves) }) { scene ->
            var frame = 0L

            suspend fun until(
                what: String,
                ready: () -> Boolean,
            ) {
                repeat(TRIES) {
                    scene.render(frame++ * FRAME_NANOS).close()
                    if (ready()) return
                    delay(WAIT_MILLIS)
                }
                error("$what never came: ${scene.labels()}")
            }

            fun shows(text: String) = scene.labels().any { text in it }

            // In Spanish first, up to the board.
            until("the saved game") { shows("Campaña de Europa") }
            scene.press("CONTINUAR")
            until("the board in Spanish") { shows("Alemania") }
            navigator.backToMainMenu()

            until("the menu") { shows("Ajustes") }
            scene.press("Ajustes")
            until("the settings") { shows("English") }
            scene.press("English")
            until("the settings in English") { shows("Settings") }
            navigator.back()

            until("the saved game in English") { shows("European Campaign") }
            assertTrue(!shows("Campaña de Europa"))
            scene.press("CONTINUE")
            until("the board in English") { shows("Germany") }

            assertTrue(!shows("Alemania"))
            val game = assertIs<Destination.Game>(navigator.current)
            assertEquals(played.actions, game.log!!.actions)
            assertEquals(played.state, game.log.state)
            assertEquals(
                "Moscow",
                game.session.context.map
                    .cityName("moscow"),
            )
        }
    }

    private fun HexMap.cityName(id: String): String? =
        hexes.firstNotNullOfOrNull { hex -> hex.city?.takeIf { it.id.value == id }?.name }

    private fun ImageComposeScene.press(label: String) =
        nodes()
            .first { node ->
                node.labels.any { it.startsWith(label) } && node.config.getOrNull(SemanticsActions.OnClick) != null
            }.click()

    private companion object {
        const val ID = "abcdefghijklmnop"
        const val PLACED = 5
        const val WIDTH = 1280
        const val HEIGHT = 800
        const val TRIES = 200
        const val WAIT_MILLIS = 50L
        const val FRAME_NANOS = 100_000_000L
    }
}

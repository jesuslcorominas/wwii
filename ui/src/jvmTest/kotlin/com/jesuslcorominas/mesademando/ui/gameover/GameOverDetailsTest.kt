package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.AppContent
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.navigation.Destination
import com.jesuslcorominas.mesademando.ui.navigation.Navigator
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settle
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** «More information», in the app: what it adds to the screen and every way to close it. */
@OptIn(InternalComposeUiApi::class)
class GameOverDetailsTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session = NewGameModel.initial(library).start(seed = 11)
    private val state =
        session.initialState.copy(
            result = GameResult.Won(listOf(Side.WESTERN_ALLIES, Side.USSR), VictoryReason.FORCE_RATIO, 7),
        )

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun app(read: (ImageComposeScene, Navigator) -> Unit) {
        applyAppLocale("es")
        val navigator = Navigator(Destination.MainMenu)
        navigator.gameOver(session, state)
        // Not the language of the system, which is another one on each machine.
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { it.copy(language = AppLanguage.SPANISH) }
        onScene(780, 1688, Density(2f), content = {
            AppContent(settings, navigator, library)
        }) { scene ->
            scene.settle()
            read(scene, navigator)
        }
    }

    private fun ImageComposeScene.press(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        settle()
    }

    private fun ImageComposeScene.open() {
        node(MORE)!!.click()
        settle()
        assertTrue(TITLE in labels())
    }

    @Test
    fun theScreenKeepsTheNewsAndTheFactsAreInTheDetails() =
        app { scene, _ ->
            val screen = scene.labels()
            assertTrue("DERROTA" in screen && "El frente se ha hundido" in screen)
            assertFalse(screen.any { "fichas" in it || "ciudades" in it || "urno" in it }, "$screen")

            scene.open()
            val details = scene.labels()
            assertTrue("Fin de la partida · turno 7" in details)
            assertTrue("Regla cumplida: superioridad" in details)
            assertTrue(details.any { it.startsWith("Tu frente se derrumba en el turno 7: ") })
            // Each side is read as one, with its goal.
            val axis = scene.nodes().single { "Eje" in it.labels }
            assertEquals(2, axis.labels.size)
            assertTrue(Regex("""\d+ fichas? en juego · \d+ ciudad(es)? · meta.\d+""").matches(axis.labels.last()))
            assertTrue("Aliados occidentales y URSS suman sus ciudades para la meta." in details)
        }

    @Test
    fun itsButtonClosesIt() =
        app { scene, navigator ->
            scene.open()
            scene.node("Cerrar")!!.click()
            scene.settle()
            assertFalse(TITLE in scene.labels())
            assertIs<Destination.GameOver>(navigator.current)
        }

    @Test
    fun escClosesItFirstAndTheSecondTimeLeavesTheScreen() =
        app { scene, navigator ->
            scene.open()
            scene.press(Key.Escape)
            assertFalse(TITLE in scene.labels())
            assertIs<Destination.GameOver>(navigator.current)

            scene.press(Key.Escape)
            assertEquals(Destination.MainMenu, navigator.current)
        }

    @Test
    fun theFocusGoesBackToTheButton() =
        app { scene, _ ->
            scene.open()
            scene.node("Cerrar")!!.click()
            scene.settle()
            assertEquals(true, scene.node(MORE)!!.config.getOrNull(SemanticsProperties.Focused))
            // So a keyboard opens it again from there.
            scene.press(Key.Enter)
            assertTrue(TITLE in scene.labels())
        }

    private companion object {
        const val MORE = "Más información"
        const val TITLE = "Cómo acabó la partida"
    }
}

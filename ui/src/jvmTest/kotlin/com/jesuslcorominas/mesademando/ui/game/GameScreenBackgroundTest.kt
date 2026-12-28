package com.jesuslcorominas.mesademando.ui.game

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.navigation.BackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.saves.InMemorySaveStorage
import com.jesuslcorominas.mesademando.ui.saves.LoadOutcome
import com.jesuslcorominas.mesademando.ui.saves.SavedGames
import com.jesuslcorominas.mesademando.ui.saves.SavesDispatcher
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settle
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialDefinition
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialFiles
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What is left saved when the app leaves the screen, as the system may close it then with no other notice. */
class GameScreenBackgroundTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session = NewGameModel.initial(library, "francia-1940").start(seed = 44)
    private val start = PlayLog.of(session.context, session.initialState)
    private val storage = InMemorySaveStorage()
    private val saves = SavedGames(storage)
    private val id = saves.newId()

    /** The person's deployment, half done. */
    private val midPhase =
        AutoDeployment.placeActive(session.context, start.state).take(PLACED).fold(start) { log, place ->
            assertIs<PlayLog.Step.Applied>(log.apply(place)).log
        }

    @Test
    fun leavingTheAppInTheMiddleOfAPhaseKeepsWhatWasPlayed() {
        assertTrue(midPhase.state.activeSide in session.yourSides)
        saves.save(id, session, start.saved, start.state)

        leaveTheApp(saveId = id, loaded = midPhase)

        val resumed = assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game.log
        assertEquals(midPhase.actions, resumed.actions)
        assertEquals(midPhase.state, resumed.state)
    }

    @Test
    fun aFinishedGameIsNotSavedAgain() {
        saves.save(id, session, start.saved, start.state)
        val result = GameResult.Drawn(start.state.turn, DrawReason.CAMPAIGN_OVER)
        val over = PlayLog.of(session.context, session.initialState.copy(result = result))

        leaveTheApp(saveId = id, loaded = over)

        assertTrue(saves.list(library).isEmpty())
    }

    @Test
    fun theTutorialIsNeverSaved() {
        val guide = TutorialDefinition.decode(TutorialFiles.real()).resolve(library)

        leaveTheApp(saveId = null, loaded = null, guide = guide)

        assertTrue(saves.list(library).isEmpty())
    }

    /** Shows the game and takes the app off the screen; everything asked to be saved is written on return. */
    private fun leaveTheApp(
        saveId: String?,
        loaded: PlayLog?,
        guide: Tutorial? = null,
    ) {
        val app = FakeLifecycle()
        ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            CompositionLocalProvider(LocalLifecycleOwner provides app, LocalBackDispatcher provides BackDispatcher()) {
                SettingsHost(SettingsRepository(InMemoryKeyValueStore())) {
                    AppTheme {
                        GameScreen(guide?.session() ?: session, saveId, loaded, saves, { _, _ -> }, {}, guide)
                    }
                }
            }
        }.use { scene ->
            app.lifecycle.currentState = Lifecycle.State.RESUMED
            scene.settle()
            app.lifecycle.currentState = Lifecycle.State.CREATED
        }
        // The saves run in the order asked: once this one has its turn, the others are done.
        runBlocking { withContext(SavesDispatcher) {} }
    }

    private class FakeLifecycle : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private companion object {
        const val PLACED = 5
        const val WIDTH = 800
        const val HEIGHT = 1200
    }
}

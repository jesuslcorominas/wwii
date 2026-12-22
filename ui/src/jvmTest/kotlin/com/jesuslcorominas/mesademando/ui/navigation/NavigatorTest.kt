package com.jesuslcorominas.mesademando.ui.navigation

import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.navigation.Destination.Credits
import com.jesuslcorominas.mesademando.ui.navigation.Destination.MainMenu
import com.jesuslcorominas.mesademando.ui.navigation.Destination.NewGame
import com.jesuslcorominas.mesademando.ui.navigation.Destination.Settings
import com.jesuslcorominas.mesademando.ui.navigation.Destination.Splash
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.saves.ResumedGame
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialDefinition
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialFiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigatorTest {
    private val session by lazy { NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 1) }

    @Test
    fun splashCannotGoBackAndLeavesOnlyTheMenu() {
        val navigator = Navigator()
        assertEquals(Splash, navigator.current)
        assertFalse(navigator.back())
        navigator.splashFinished()
        assertEquals(listOf(MainMenu), navigator.backStack)
        assertFalse(navigator.canGoBack)
        assertFalse(navigator.back())
    }

    @Test
    fun menusGoBackToThePreviousScreen() {
        val navigator = Navigator(MainMenu)
        navigator.openSettings()
        navigator.openCredits()
        assertEquals(listOf(MainMenu, Settings, Credits), navigator.backStack)
        assertTrue(navigator.back())
        assertEquals(Settings, navigator.current)
        assertTrue(navigator.back())
        assertEquals(MainMenu, navigator.current)
        navigator.openNewGame()
        navigator.openNewGame()
        assertEquals(listOf(MainMenu, NewGame), navigator.backStack)
    }

    @Test
    fun theGameAndItsEndGoBackToTheMainMenu() {
        val navigator = Navigator(MainMenu)
        navigator.openNewGame()
        navigator.startGame(session, SAVE_ID)
        assertEquals(listOf(MainMenu, Destination.Game(session, SAVE_ID)), navigator.backStack)
        navigator.gameOver(session, session.initialState)
        assertEquals(listOf(MainMenu, Destination.GameOver(session, session.initialState)), navigator.backStack)
        assertTrue(navigator.back())
        assertEquals(listOf(MainMenu), navigator.backStack)
        navigator.startGame(session, SAVE_ID)
        navigator.backToMainMenu()
        assertEquals(listOf(MainMenu), navigator.backStack)
    }

    @Test
    fun theTutorialSitsOnTheMainMenu() {
        val tutorial = TutorialDefinition.decode(TutorialFiles.real()).resolve(GameLibrary.of(TestData.documents()))
        val guided = tutorial.session()
        val navigator = Navigator(MainMenu)
        navigator.openRulebook()

        navigator.startTutorial(guided, tutorial)

        assertEquals(listOf(MainMenu, Destination.Tutorial(guided, tutorial)), navigator.backStack)
        assertTrue(navigator.back())
        assertEquals(listOf(MainMenu), navigator.backStack)
    }

    @Test
    fun savedGamesAreLoadedFromTheMenuOrTheList() {
        val navigator = Navigator(MainMenu)
        navigator.openSavedGames()
        navigator.openSavedGames()
        assertEquals(listOf(MainMenu, Destination.SavedGames), navigator.backStack)
        navigator.loadGame(SAVE_ID)
        assertEquals(listOf(MainMenu, Destination.SavedGames, Destination.LoadGame(SAVE_ID)), navigator.backStack)
        assertTrue(navigator.back())
        assertEquals(Destination.SavedGames, navigator.current)
        navigator.backToMainMenu()
        navigator.loadGame(SAVE_ID)
        assertEquals(listOf(MainMenu, Destination.LoadGame(SAVE_ID)), navigator.backStack)
    }

    @Test
    fun aLoadedGameSitsOnTheMainMenuSoBackNeverReturnsToTheList() {
        val navigator = Navigator(MainMenu)
        navigator.openSavedGames()
        navigator.loadGame(SAVE_ID)
        val log = PlayLog.of(session.context, session.initialState)

        navigator.resumeGame(ResumedGame(SAVE_ID, session, log))

        assertEquals(listOf(MainMenu, Destination.Game(session, SAVE_ID, log)), navigator.backStack)
        assertTrue(navigator.back())
        assertEquals(listOf(MainMenu), navigator.backStack)
    }

    @Test
    fun windowWidthClassThresholds() {
        assertEquals(WindowWidthClass.COMPACT, WindowWidthClass.of(360.dp))
        assertEquals(WindowWidthClass.COMPACT, WindowWidthClass.of(599.dp))
        assertEquals(WindowWidthClass.MEDIUM, WindowWidthClass.of(600.dp))
        assertEquals(WindowWidthClass.MEDIUM, WindowWidthClass.of(839.dp))
        assertEquals(WindowWidthClass.EXPANDED, WindowWidthClass.of(840.dp))
    }

    private companion object {
        const val SAVE_ID = "abcdefghijklmnop"
    }
}

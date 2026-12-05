package com.jesuslcorominas.wwii.ui.navigation

import androidx.compose.ui.unit.dp
import com.jesuslcorominas.wwii.ui.TestData
import com.jesuslcorominas.wwii.ui.navigation.Destination.Credits
import com.jesuslcorominas.wwii.ui.navigation.Destination.MainMenu
import com.jesuslcorominas.wwii.ui.navigation.Destination.NewGame
import com.jesuslcorominas.wwii.ui.navigation.Destination.Settings
import com.jesuslcorominas.wwii.ui.navigation.Destination.Splash
import com.jesuslcorominas.wwii.ui.newgame.GameLibrary
import com.jesuslcorominas.wwii.ui.newgame.NewGameModel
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
        navigator.startGame(session)
        assertEquals(listOf(MainMenu, Destination.Game(session)), navigator.backStack)
        navigator.gameOver(session, session.initialState)
        assertEquals(listOf(MainMenu, Destination.GameOver(session, session.initialState)), navigator.backStack)
        assertTrue(navigator.back())
        assertEquals(listOf(MainMenu), navigator.backStack)
        navigator.startGame(session)
        navigator.backToMainMenu()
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
}

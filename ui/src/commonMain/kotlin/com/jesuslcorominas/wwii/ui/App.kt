package com.jesuslcorominas.wwii.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.jesuslcorominas.wwii.ui.board.SampleBoard
import com.jesuslcorominas.wwii.ui.game.GameScreen
import com.jesuslcorominas.wwii.ui.gamedata.ResourceGameData
import com.jesuslcorominas.wwii.ui.gameover.GameOverScreen
import com.jesuslcorominas.wwii.ui.menu.MainMenuScreen
import com.jesuslcorominas.wwii.ui.menu.SplashScreen
import com.jesuslcorominas.wwii.ui.navigation.Destination
import com.jesuslcorominas.wwii.ui.navigation.Navigator
import com.jesuslcorominas.wwii.ui.navigation.WindowWidthClassProvider
import com.jesuslcorominas.wwii.ui.newgame.GameLibrary
import com.jesuslcorominas.wwii.ui.newgame.NewGameScreen
import com.jesuslcorominas.wwii.ui.settings.CreditsScreen
import com.jesuslcorominas.wwii.ui.settings.SettingsHost
import com.jesuslcorominas.wwii.ui.settings.SettingsRepository
import com.jesuslcorominas.wwii.ui.settings.SettingsScreen
import com.jesuslcorominas.wwii.ui.settings.rememberKeyValueStore
import com.jesuslcorominas.wwii.ui.theme.AppColors
import com.jesuslcorominas.wwii.ui.theme.WwiiTheme

/**
 * Root composable shared by every launcher: settings, theme, the game data and the navigation of the app.
 * With [measureOnStart] it opens the sample board straight away and runs its measuring tour
 * (`docs/rendimiento-tablero.md`), without the menus.
 */
@Composable
fun App(measureOnStart: Boolean = false) {
    val store = rememberKeyValueStore()
    val settings = remember(store) { SettingsRepository(store) }
    if (measureOnStart) {
        SettingsHost(settings) {
            WwiiTheme {
                Box(Modifier.fillMaxSize().background(AppColors.background)) { SampleBoard(measureOnStart = true) }
            }
        }
        return
    }
    val navigator = remember { Navigator() }
    var library by remember { mutableStateOf<GameLibrary?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        loadFailed = false
        library =
            try {
                ResourceGameData.library()
            } catch (e: Exception) {
                loadFailed = true
                null
            }
        if (library != null && navigator.current == Destination.Splash) navigator.splashFinished()
    }
    AppContent(settings, navigator, library, loadFailed, onRetry = { attempt++ })
}

/** The app around [navigator]'s current destination, with the data already loaded (or not yet). */
@Composable
internal fun AppContent(
    settings: SettingsRepository,
    navigator: Navigator,
    library: GameLibrary?,
    loadFailed: Boolean = false,
    onRetry: () -> Unit = {},
) {
    SettingsHost(settings) {
        WwiiTheme {
            WindowWidthClassProvider {
                AppNavHost(navigator, library, loadFailed, onRetry)
            }
        }
    }
}

/** Draws the current destination and routes back (system, gesture or Esc) to the navigator. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun AppNavHost(
    navigator: Navigator,
    library: GameLibrary?,
    loadFailed: Boolean,
    onRetry: () -> Unit,
) {
    BackHandler(enabled = navigator.canGoBack) { navigator.back() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier
            .fillMaxSize()
            .background(AppColors.background)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                event.type == KeyEventType.KeyUp && event.key == Key.Escape && navigator.back()
            },
    ) {
        when (val destination = navigator.current) {
            Destination.Splash -> SplashScreen(failed = loadFailed, onRetry = onRetry)
            Destination.MainMenu ->
                MainMenuScreen(
                    onNewGame = navigator::openNewGame,
                    onSettings = navigator::openSettings,
                )
            Destination.NewGame ->
                library?.let { NewGameScreen(it, onBack = { navigator.back() }, onStart = navigator::startGame) }
            is Destination.Game ->
                GameScreen(destination.session, onGameOver = { navigator.gameOver(destination.session, it) })
            is Destination.GameOver ->
                GameOverScreen(
                    destination.session,
                    destination.finalState,
                    onNewGame = {
                        navigator.backToMainMenu()
                        navigator.openNewGame()
                    },
                    onMenu = navigator::backToMainMenu,
                )
            Destination.Settings -> SettingsScreen(onBack = { navigator.back() }, onCredits = navigator::openCredits)
            Destination.Credits -> CreditsScreen(onBack = { navigator.back() })
        }
    }
}

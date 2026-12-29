package com.jesuslcorominas.mesademando.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.jesuslcorominas.mesademando.services.AppServices
import com.jesuslcorominas.mesademando.services.CrashReporter
import com.jesuslcorominas.mesademando.ui.board.SampleBoard
import com.jesuslcorominas.mesademando.ui.game.GameScreen
import com.jesuslcorominas.mesademando.ui.gamedata.DataNames
import com.jesuslcorominas.mesademando.ui.gamedata.ResourceGameData
import com.jesuslcorominas.mesademando.ui.gameover.Endings
import com.jesuslcorominas.mesademando.ui.gameover.GameOverScreen
import com.jesuslcorominas.mesademando.ui.menu.MainMenuScreen
import com.jesuslcorominas.mesademando.ui.menu.SplashScreen
import com.jesuslcorominas.mesademando.ui.navigation.BackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.Destination
import com.jesuslcorominas.mesademando.ui.navigation.LocalBackDispatcher
import com.jesuslcorominas.mesademando.ui.navigation.Navigator
import com.jesuslcorominas.mesademando.ui.navigation.WindowWidthClassProvider
import com.jesuslcorominas.mesademando.ui.navigation.escapeAsBack
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameScreen
import com.jesuslcorominas.mesademando.ui.rulebook.RulebookScreen
import com.jesuslcorominas.mesademando.ui.saves.InMemorySaveStorage
import com.jesuslcorominas.mesademando.ui.saves.LoadGameScreen
import com.jesuslcorominas.mesademando.ui.saves.SaveEntry
import com.jesuslcorominas.mesademando.ui.saves.SavedGames
import com.jesuslcorominas.mesademando.ui.saves.SavedGamesScreen
import com.jesuslcorominas.mesademando.ui.saves.SavesDispatcher
import com.jesuslcorominas.mesademando.ui.saves.rememberNow
import com.jesuslcorominas.mesademando.ui.saves.rememberSaveStorage
import com.jesuslcorominas.mesademando.ui.settings.CreditsScreen
import com.jesuslcorominas.mesademando.ui.settings.LocalLanguage
import com.jesuslcorominas.mesademando.ui.settings.LocalSettings
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.SettingsScreen
import com.jesuslcorominas.mesademando.ui.settings.rememberKeyValueStore
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialRun
import com.jesuslcorominas.mesademando.ui.tutorial.withTutorialProgress
import com.jesuslcorominas.mesademando.ui.tutorial.withTutorialRestarted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Root composable shared by every launcher: settings, theme, the game data and the navigation of the app.
 * With [measureOnStart] it opens the sample board straight away and runs its measuring tour
 * (`docs/rendimiento-tablero.md`), without the menus. [services] are the external services the launcher
 * chose (`docs/firebase.md`); without them the app uses the local ones, which need no network.
 * [privacyPolicyUrl] is the page with the privacy policy of the app the launcher ships: Settings links to it,
 * and without it there is no link. [brand] are the images of the game for the splash, which draws a plain
 * mark without them.
 */
@Composable
fun App(
    measureOnStart: Boolean = false,
    services: AppServices = AppServices.local(),
    privacyPolicyUrl: String? = null,
    brand: GameBrand? = null,
) {
    val store = rememberKeyValueStore()
    val settings = remember(store) { SettingsRepository(store) }
    val saveStorage = rememberSaveStorage()
    val saves = remember(saveStorage) { SavedGames(saveStorage) }
    if (measureOnStart) {
        SettingsHost(settings) {
            AppTheme {
                Box(Modifier.fillMaxSize().background(AppColors.background)) { SampleBoard(measureOnStart = true) }
            }
        }
        return
    }
    val navigator = remember { Navigator() }
    var library by remember { mutableStateOf<GameLibrary?>(null) }
    var tutorial by remember { mutableStateOf<Tutorial?>(null) }
    var endings by remember { mutableStateOf<Map<String, Endings>>(emptyMap()) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        loadFailed = false
        library = loadLibrary(services.crashReporter)
        loadFailed = library == null
        // Loaded apart: a broken tutorial only takes its card away.
        tutorial = library?.let { loadOrReport(services.crashReporter) { ResourceGameData.tutorial(it) } }
        if (library != null && navigator.current == Destination.Splash) navigator.splashFinished()
        // Last and one by one: a broken file only leaves its setup with the general news.
        endings = library?.let { loadEndings(services.crashReporter, it) }.orEmpty()
    }
    CompositionLocalProvider(LocalAppServices provides services) {
        AppContent(settings, navigator, library, saves, loadFailed, onRetry = {
            attempt++
        }, tutorial = tutorial, endings = endings, privacyPolicyUrl = privacyPolicyUrl, brand = brand)
    }
}

/**
 * The game data with their names in every language of the data, or null when the data fail. A broken file of names
 * is reported and only leaves its language with the names of the data.
 */
internal suspend fun loadLibrary(
    crashReporter: CrashReporter,
    languages: suspend () -> List<String> = ResourceGameData::languages,
    names: suspend (String) -> DataNames = ResourceGameData::names,
): GameLibrary? {
    val library = loadOrReport(crashReporter) { ResourceGameData.library() } ?: return null
    val byLanguage =
        loadOrReport(crashReporter) { languages() }
            .orEmpty()
            .mapNotNull { language -> loadOrReport(crashReporter) { names(language) }?.let { language to it } }
            .toMap()
    return library.withNames(byLanguage)
}

/** The news of the ends of the games by setup id, without the files that fail. */
private suspend fun loadEndings(
    crashReporter: CrashReporter,
    library: GameLibrary,
): Map<String, Endings> =
    loadOrReport(crashReporter) { ResourceGameData.index().endings }
        .orEmpty()
        .mapNotNull { name -> loadOrReport(crashReporter) { ResourceGameData.endings(name, library) } }
        .associateBy { it.setup }

/** The external services of the app, provided by [App]: the local ones outside it (previews, tests). */
internal val LocalAppServices = staticCompositionLocalOf { AppServices.local() }

/**
 * The data from [load], or null when it fails; the failure goes to [crashReporter]. A cancelled load is not
 * a failure: it goes on cancelling.
 */
internal suspend fun <T : Any> loadOrReport(
    crashReporter: CrashReporter,
    load: suspend () -> T,
): T? =
    try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        crashReporter.recordException(e)
        null
    }

/**
 * The app around [navigator]'s current destination, with the data already loaded (or not yet). The one place where
 * the data get their names in the language of the texts: every screen below is given the named [library].
 */
@Composable
internal fun AppContent(
    settings: SettingsRepository,
    navigator: Navigator,
    library: GameLibrary?,
    saves: SavedGames = remember { SavedGames(InMemorySaveStorage()) },
    loadFailed: Boolean = false,
    onRetry: () -> Unit = {},
    tutorial: Tutorial? = null,
    endings: Map<String, Endings> = emptyMap(),
    privacyPolicyUrl: String? = null,
    brand: GameBrand? = null,
) {
    val back = remember { BackDispatcher() }
    SettingsHost(settings) {
        AppTheme {
            WindowWidthClassProvider {
                val language = LocalLanguage.current
                val named = remember(library, language) { library?.inLanguage(language) }
                val guide = remember(named, tutorial) { named?.let { tutorial?.inLibrary(it) } }
                CompositionLocalProvider(LocalBackDispatcher provides back) {
                    AppNavHost(
                        navigator,
                        named,
                        guide,
                        endings,
                        saves,
                        back,
                        loadFailed,
                        onRetry,
                        privacyPolicyUrl,
                        brand,
                    )
                }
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
    tutorial: Tutorial?,
    endings: Map<String, Endings>,
    saves: SavedGames,
    back: BackDispatcher,
    loadFailed: Boolean,
    onRetry: () -> Unit,
    privacyPolicyUrl: String?,
    brand: GameBrand?,
) {
    fun goBack(): Boolean = back.dispatch() || navigator.back()
    BackHandler(enabled = navigator.canGoBack || back.intercepts) { goBack() }
    // Listing, naming and deleting entries touch the storage: off the main thread.
    val scope = rememberCoroutineScope()
    // The saved games, read again each time a menu that shows them opens (null while reading).
    var savedGames by remember { mutableStateOf<List<SaveEntry>?>(null) }
    var listVersion by remember { mutableIntStateOf(0) }
    val current = navigator.current
    val showsSaves = current == Destination.MainMenu || current == Destination.SavedGames
    LaunchedEffect(showsSaves, library, listVersion) {
        if (showsSaves && library != null) savedGames = withContext(SavesDispatcher) { saves.list(library) }
    }
    val settings = LocalSettings.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier
            .fillMaxSize()
            .background(AppColors.background)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                escapeAsBack(event.key, event.type, navigator.canGoBack || back.intercepts, ::goBack)
            },
    ) {
        val now = rememberNow()
        when (val destination = current) {
            Destination.Splash -> SplashScreen(brand, failed = loadFailed, onRetry = onRetry)
            Destination.MainMenu -> {
                val entries = savedGames.orEmpty()
                MainMenuScreen(
                    onNewGame = navigator::openNewGame,
                    onSettings = navigator::openSettings,
                    continueGame = entries.firstNotNullOfOrNull { (it as? SaveEntry.Loadable)?.summary },
                    hasSavedGames = entries.isNotEmpty(),
                    now = now,
                    onContinue = navigator::loadGame,
                    onLoadGame = navigator::openSavedGames,
                    onRules = navigator::openRulebook.takeIf { library != null },
                )
            }
            Destination.NewGame ->
                library?.let {
                    NewGameScreen(
                        it,
                        onBack = { navigator.back() },
                        onStart = { session ->
                            scope.launch {
                                val id = withContext(SavesDispatcher) { saves.newId() }
                                // A second tap while the id was being drawn finds the game already started.
                                if (navigator.current == Destination.NewGame) navigator.startGame(session, id)
                            }
                        },
                    )
                }
            Destination.SavedGames ->
                SavedGamesScreen(
                    entries = savedGames,
                    now = now,
                    onOpen = navigator::loadGame,
                    onDelete = { id ->
                        scope.launch {
                            withContext(SavesDispatcher) { saves.delete(id) }
                            listVersion++
                        }
                    },
                    onBack = { navigator.back() },
                )
            is Destination.LoadGame ->
                library?.let {
                    LoadGameScreen(
                        id = destination.id,
                        saves = saves,
                        library = it,
                        summary =
                            savedGames?.firstNotNullOfOrNull { entry ->
                                (entry as? SaveEntry.Loadable)?.summary?.takeIf { s -> s.id == destination.id }
                            },
                        onLoaded = navigator::resumeGame,
                        onBack = { navigator.back() },
                    )
                }
            is Destination.Game ->
                GameScreen(
                    session = destination.session,
                    saveId = destination.saveId,
                    loaded = destination.log,
                    saves = saves,
                    onGameOver = { state, taken -> navigator.gameOver(destination.session, state, taken) },
                    onExit = navigator::backToMainMenu,
                )
            is Destination.GameOver ->
                GameOverScreen(
                    destination.session,
                    destination.finalState,
                    destination.takenLastTurn,
                    endings[destination.session.context.setup.id],
                    onNewGame = {
                        navigator.backToMainMenu()
                        navigator.openNewGame()
                    },
                    onMenu = navigator::backToMainMenu,
                )
            Destination.Settings ->
                SettingsScreen(
                    onBack = { navigator.back() },
                    onCredits = navigator::openCredits,
                    privacyPolicyUrl = privacyPolicyUrl,
                )
            Destination.Credits -> CreditsScreen(onBack = { navigator.back() })
            Destination.Rulebook ->
                library?.setups?.firstOrNull()?.let {
                    RulebookScreen(
                        it,
                        onBack = { navigator.back() },
                        tutorial = tutorial,
                        onStartTutorial = { guided ->
                            val session = guided.session()
                            settings.update { saved -> saved.withTutorialProgress(TutorialRun(session.yourSides)) }
                            navigator.startTutorial(session, guided)
                        },
                        onRestartTutorial = { guided ->
                            val session = guided.session()
                            settings.update { saved ->
                                saved.withTutorialRestarted().withTutorialProgress(TutorialRun(session.yourSides))
                            }
                            navigator.startTutorial(session, guided)
                        },
                    )
                }
            is Destination.Tutorial ->
                GameScreen(
                    session = destination.session,
                    saveId = null,
                    loaded = null,
                    saves = saves,
                    onGameOver = { state, taken -> navigator.gameOver(destination.session, state, taken) },
                    onExit = navigator::backToMainMenu,
                    guide = destination.tutorial,
                )
        }
    }
}

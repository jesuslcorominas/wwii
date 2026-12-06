package com.jesuslcorominas.wwii.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.ui.board.AutoDeployment
import com.jesuslcorominas.wwii.ui.board.BoardData
import com.jesuslcorominas.wwii.ui.board.play.PlayLog
import com.jesuslcorominas.wwii.ui.board.play.PlayableBoard
import com.jesuslcorominas.wwii.ui.board.play.ProvisionalPhaseButton
import com.jesuslcorominas.wwii.ui.navigation.BackInterceptor
import com.jesuslcorominas.wwii.ui.newgame.GameSession
import com.jesuslcorominas.wwii.ui.resources.Res
import com.jesuslcorominas.wwii.ui.resources.board_error
import com.jesuslcorominas.wwii.ui.resources.board_loading
import com.jesuslcorominas.wwii.ui.saves.GameSaver
import com.jesuslcorominas.wwii.ui.saves.SavedGames
import com.jesuslcorominas.wwii.ui.saves.rememberNow
import com.jesuslcorominas.wwii.ui.theme.AppColors
import com.jesuslcorominas.wwii.ui.theme.AppSpacing
import com.jesuslcorominas.wwii.ui.theme.AppTheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The game destination: the board of [session]. The game rotates with the device (only the menus stay in
 * portrait). Until the deployment screen exists (#21) a new game ([loaded] null) is deployed automatically,
 * with engine actions. When the state has a result, the saved entry goes and [onGameOver] takes it to the
 * end of the game.
 *
 * The sides the person plays ([GameSession.yourSides]) move their counters on the board
 * ([PlayableBoard]); the game lives in a [PlayLog], saved as the entry [saveId] of [saves] when the game
 * starts, at the end of each phase and from the game menu ([GameSaver]). «Back» opens and closes the game
 * menu, once the board has dropped any selection. Until the HUD (#22), a provisional button closes the
 * current phase of whoever is playing.
 */
@Composable
internal fun GameScreen(
    session: GameSession,
    saveId: String,
    loaded: PlayLog?,
    saves: SavedGames,
    onGameOver: (GameState) -> Unit,
    onExit: () -> Unit,
) {
    var data by remember(session) { mutableStateOf<BoardData?>(null) }
    var failed by remember(session) { mutableStateOf(false) }
    var log by remember(session) {
        mutableStateOf(
            loaded
                ?: PlayLog.of(
                    session.context,
                    session.initialState,
                    AutoDeployment.actions(session.context, session.initialState),
                ),
        )
    }
    var menuOpen by remember(session) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val saver = remember(session, saveId) { GameSaver(saves, saveId, session, scope) }
    val status by saver.status.collectAsState()
    val state = log.state

    fun onLog(next: PlayLog) {
        saver.onStep(log.state, next.state, next.saved)
        log = next
    }

    LaunchedEffect(saver) { if (loaded == null) saver.save(log.saved, log.state) }
    LaunchedEffect(session) {
        runCatching { BoardData.forGame(session.context) { Res.readBytes(it).decodeToString() } }
            .onSuccess { data = it }
            .onFailure { failed = true }
    }
    LaunchedEffect(state) {
        if (state.result != null) {
            saver.delete().await()
            onGameOver(state)
        }
    }
    // Registered before the board, so a selection on the board takes «back» first; with the menu open the
    // board lets it through, so «back» closes the menu first.
    BackInterceptor { menuOpen = !menuOpen }

    Box(Modifier.fillMaxSize()) {
        val ready = data
        when {
            ready != null ->
                PlayableBoard(
                    data = ready,
                    log = log,
                    onLog = ::onLog,
                    humanSides = session.yourSides,
                    backEnabled = !menuOpen,
                    modifier = Modifier.fillMaxSize(),
                    overlay = {
                        GameMenuButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(AppSpacing.md),
                        )
                        ProvisionalPhaseButton(
                            log,
                            ::onLog,
                            Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(AppSpacing.md),
                        )
                    },
                )
            failed -> Message { Text(stringResource(Res.string.board_error), color = AppColors["error"]) }
            else ->
                Message {
                    CircularProgressIndicator(color = AppColors.primary)
                    Text(
                        stringResource(Res.string.board_loading),
                        style = AppTheme.type.bodyLg,
                        color = AppColors.onSurface,
                    )
                }
        }
        if (menuOpen) {
            GameMenu(
                session = session,
                status = status,
                now = rememberNow(),
                onSave = { saver.save(log.saved, log.state) },
                onExit = {
                    val current = log
                    scope.launch {
                        saver.save(current.saved, current.state).await()
                        onExit()
                    }
                },
                onClose = { menuOpen = false },
            )
        }
    }
}

@Composable
private fun Message(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) { content() }
    }
}

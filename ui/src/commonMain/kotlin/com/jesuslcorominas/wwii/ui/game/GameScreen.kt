package com.jesuslcorominas.wwii.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.ui.board.AutoDeployment
import com.jesuslcorominas.wwii.ui.board.Board
import com.jesuslcorominas.wwii.ui.board.BoardData
import com.jesuslcorominas.wwii.ui.newgame.GameSession
import com.jesuslcorominas.wwii.ui.resources.Res
import com.jesuslcorominas.wwii.ui.resources.board_error
import com.jesuslcorominas.wwii.ui.resources.board_loading
import com.jesuslcorominas.wwii.ui.theme.AppColors
import com.jesuslcorominas.wwii.ui.theme.AppSpacing
import com.jesuslcorominas.wwii.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The game destination: the board of [session]. The game rotates with the device (only the menus stay in
 * portrait). Until the deployment screen exists (#21) the initial deployment is placed automatically. When
 * the state has a result, [onGameOver] takes it to the end of the game; the HUD and the game menu come
 * with #22 and #24, and «back» leaves to the main menu meanwhile.
 */
@Composable
internal fun GameScreen(
    session: GameSession,
    onGameOver: (GameState) -> Unit,
) {
    var data by remember(session) { mutableStateOf<BoardData?>(null) }
    var failed by remember(session) { mutableStateOf(false) }
    val state = remember(session) { AutoDeployment.deploy(session.context, session.initialState) }
    LaunchedEffect(session) {
        runCatching { BoardData.forGame(session.context) { Res.readBytes(it).decodeToString() } }
            .onSuccess { data = it }
            .onFailure { failed = true }
    }
    LaunchedEffect(state) { if (state.result != null) onGameOver(state) }

    val ready = data
    when {
        ready != null -> Board(ready, state, Modifier.fillMaxSize())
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

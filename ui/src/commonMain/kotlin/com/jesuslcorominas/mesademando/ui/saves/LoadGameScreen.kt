package com.jesuslcorominas.mesademando.ui.saves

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.jesuslcorominas.mesademando.ui.components.SecondaryButton
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.back
import com.jesuslcorominas.mesademando.ui.resources.load_game_failed
import com.jesuslcorominas.mesademando.ui.resources.load_game_preparing
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * Loading of a saved game (mock `CargaPartida`): the campaign and the position of the game ([summary], when
 * the list knew it) while the game is read and replayed off the main thread; then [onLoaded] opens its
 * board. If it cannot be loaded, why, and «Back».
 */
@Composable
internal fun LoadGameScreen(
    id: String,
    saves: SavedGames,
    library: GameLibrary,
    summary: SaveSummary?,
    onLoaded: (ResumedGame) -> Unit,
    onBack: () -> Unit,
) {
    var problem by remember(id) { mutableStateOf<SaveProblem?>(null) }
    LaunchedEffect(id) {
        when (val outcome = withContext(Dispatchers.Default) { saves.load(id, library) }) {
            is LoadOutcome.Loaded -> onLoaded(outcome.game)
            is LoadOutcome.Failed -> problem = outcome.problem
        }
    }
    LoadGameContent(summary, problem, onBack)
}

@Composable
internal fun LoadGameContent(
    summary: SaveSummary?,
    problem: SaveProblem?,
    onBack: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().safeDrawingPadding().padding(AppSpacing.xxl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            if (summary != null) {
                Text(summary.setupName, style = AppTheme.type.headlineMd, color = AppColors.onSurface)
                Text(
                    summaryFacts(summary),
                    style = AppTheme.type.bodyMd,
                    color = AppColors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (problem == null) {
                CircularProgressIndicator(color = AppColors.primary)
                Text(
                    stringResource(Res.string.load_game_preparing),
                    style = AppTheme.type.bodyLg,
                    color = AppColors.onSurface,
                )
            } else {
                Text(
                    stringResource(Res.string.load_game_failed),
                    style = AppTheme.type.titleMd,
                    color = AppColors["error"],
                )
                Text(
                    problemText(problem),
                    style = AppTheme.type.bodyMd,
                    color = AppColors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                SecondaryButton(stringResource(Res.string.back), onBack)
            }
        }
    }
}

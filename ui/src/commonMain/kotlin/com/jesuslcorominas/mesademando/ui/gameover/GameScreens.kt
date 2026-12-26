package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.ui.components.PrimaryButton
import com.jesuslcorominas.mesademando.ui.components.SecondaryButton
import com.jesuslcorominas.mesademando.ui.components.SideSwatch
import com.jesuslcorominas.mesademando.ui.components.sideNames
import com.jesuslcorominas.mesademando.ui.game.hud.periodText
import com.jesuslcorominas.mesademando.ui.navigation.BackInterceptor
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.content_language
import com.jesuslcorominas.mesademando.ui.resources.game_over_date
import com.jesuslcorominas.mesademando.ui.resources.game_over_defeat
import com.jesuslcorominas.mesademando.ui.resources.game_over_draw
import com.jesuslcorominas.mesademando.ui.resources.game_over_more
import com.jesuslcorominas.mesademando.ui.resources.game_over_title
import com.jesuslcorominas.mesademando.ui.resources.game_over_victory
import com.jesuslcorominas.mesademando.ui.resources.menu
import com.jesuslcorominas.mesademando.ui.resources.menu_new_game
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** End of the game: the news of how it ended, and the facts behind them on demand ([GameOverDetails]). */
@Composable
internal fun GameOverScreen(
    session: GameSession,
    finalState: GameState,
    takenLastTurn: List<CityId>,
    endings: Endings?,
    onNewGame: () -> Unit,
    onMenu: () -> Unit,
) {
    val report =
        remember(session, finalState, takenLastTurn, endings) {
            GameOverReport.of(session, finalState, takenLastTurn, endings)
        }
    var details by remember { mutableStateOf(false) }
    val more = remember { FocusRequester() }

    fun close() {
        details = false
        // Back to where the person was, for a keyboard or a screen reader.
        more.requestFocus()
    }
    // Whoever gets the key or the gesture, the dialog or the app, back closes the details first.
    BackInterceptor(enabled = details, onBack = ::close)
    MenuFrame {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            News(report, Modifier.weight(1f))
            Column(
                Modifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                SecondaryButton(
                    stringResource(Res.string.game_over_more),
                    onClick = { details = true },
                    modifier = Modifier.fillMaxWidth().focusRequester(more),
                )
                PrimaryButton(stringResource(Res.string.menu_new_game), onNewGame)
                SecondaryButton(stringResource(Res.string.menu), onMenu, Modifier.fillMaxWidth())
            }
        }
    }
    if (details) GameOverDetails(report, ::close)
}

@Composable
private fun News(
    report: GameOverReport,
    modifier: Modifier = Modifier,
) {
    val story = storyText(report.story)
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = AppSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(AppSpacing.xxxl))
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            report.winners.forEach { SideSwatch(it, size = 48.dp) }
        }
        Spacer(Modifier.height(AppSpacing.lg))
        Text(
            dateLine(report).uppercase(),
            style = AppTheme.type.labelSm,
            color = AppColors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            outcomeText(report.outcome).uppercase(),
            style = AppTheme.type.headlineLg,
            color = AppColors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (report.namesWinners) {
            Text(
                sideNames(report.winners),
                style = AppTheme.type.titleMd,
                color = AppColors.primary,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            story.headline,
            style = AppTheme.type.headlineMd,
            color = AppColors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = AppSpacing.lg),
        )
        Text(
            story.body,
            style = AppTheme.type.bodyLg,
            color = AppColors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = AppSpacing.sm, bottom = AppSpacing.xxl),
        )
    }
}

@Composable
internal fun outcomeText(outcome: Outcome): String =
    stringResource(
        when (outcome) {
            Outcome.VICTORY -> Res.string.game_over_victory
            Outcome.DEFEAT -> Res.string.game_over_defeat
            Outcome.DRAW -> Res.string.game_over_draw
        },
    )

/** «Fin de la partida · May–ago 1945», without the date when the setup has no calendar. */
@Composable
private fun dateLine(report: GameOverReport): String =
    report.period?.let { stringResource(Res.string.game_over_date, periodText(it)) }
        ?: stringResource(Res.string.game_over_title)

/** [story] in the language of the interface. */
@Composable
internal fun storyText(story: Story): EndingStory =
    when (story) {
        is Story.General -> EndingStory(stringResource(story.headline), stringResource(story.body))
        is Story.Written -> story.texts.getValue(stringResource(Res.string.content_language))
    }

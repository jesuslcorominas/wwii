package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.ui.components.Hint
import com.jesuslcorominas.mesademando.ui.components.PrimaryButton
import com.jesuslcorominas.mesademando.ui.components.RowDivider
import com.jesuslcorominas.mesademando.ui.components.SecondaryButton
import com.jesuslcorominas.mesademando.ui.components.SectionLabel
import com.jesuslcorominas.mesademando.ui.components.SideSwatch
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.components.sideNames
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.breakdown
import com.jesuslcorominas.mesademando.ui.resources.breakdown_cities
import com.jesuslcorominas.mesademando.ui.resources.breakdown_counters
import com.jesuslcorominas.mesademando.ui.resources.breakdown_objectives
import com.jesuslcorominas.mesademando.ui.resources.breakdown_side
import com.jesuslcorominas.mesademando.ui.resources.game_over_draw
import com.jesuslcorominas.mesademando.ui.resources.game_over_eyebrow
import com.jesuslcorominas.mesademando.ui.resources.game_over_victory
import com.jesuslcorominas.mesademando.ui.resources.game_over_you_lost
import com.jesuslcorominas.mesademando.ui.resources.game_over_you_won
import com.jesuslcorominas.mesademando.ui.resources.heaviest_winner
import com.jesuslcorominas.mesademando.ui.resources.menu
import com.jesuslcorominas.mesademando.ui.resources.menu_new_game
import com.jesuslcorominas.mesademando.ui.resources.reason_annihilation
import com.jesuslcorominas.mesademando.ui.resources.reason_campaign_over
import com.jesuslcorominas.mesademando.ui.resources.reason_force_ratio
import com.jesuslcorominas.mesademando.ui.resources.reason_hold_all_cities
import com.jesuslcorominas.mesademando.ui.resources.reason_hold_cities_at_end
import com.jesuslcorominas.mesademando.ui.resources.reason_simultaneous_victory
import com.jesuslcorominas.mesademando.ui.resources.reason_surrender
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

@Composable
private fun reasonText(
    summary: GameOverSummary,
    session: GameSession,
): String =
    when (summary.victoryReason) {
        VictoryReason.SURRENDER -> stringResource(Res.string.reason_surrender)
        VictoryReason.ANNIHILATION -> stringResource(Res.string.reason_annihilation)
        VictoryReason.FORCE_RATIO ->
            stringResource(Res.string.reason_force_ratio, session.context.ruleset.config.victory.forceRatio)
        VictoryReason.HOLD_ALL_CITIES -> stringResource(Res.string.reason_hold_all_cities)
        VictoryReason.HOLD_CITIES_AT_END -> stringResource(Res.string.reason_hold_cities_at_end)
        null ->
            when (summary.drawReason) {
                DrawReason.CAMPAIGN_OVER -> stringResource(Res.string.reason_campaign_over)
                DrawReason.SIMULTANEOUS_VICTORY, null -> stringResource(Res.string.reason_simultaneous_victory)
            }
    }

/** End of the game (mock `FinPartida`): result, reason and the breakdown by side. */
@Composable
internal fun GameOverScreen(
    session: GameSession,
    finalState: GameState,
    onNewGame: () -> Unit,
    onMenu: () -> Unit,
) {
    val summary = GameOverSummary.of(session, finalState)
    MenuFrame {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.xxl),
            ) {
                Spacer(Modifier.height(AppSpacing.xxxl))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md, Alignment.CenterHorizontally),
                ) {
                    summary.winners.forEach { SideSwatch(it, size = 48.dp) }
                }
                Spacer(Modifier.height(AppSpacing.lg))
                Text(
                    stringResource(Res.string.game_over_eyebrow, summary.turn).uppercase(),
                    style = AppTheme.type.labelSm,
                    color = AppColors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (summary.isDraw) {
                        stringResource(Res.string.game_over_draw)
                    } else {
                        stringResource(Res.string.game_over_victory, sideNames(summary.winners))
                    },
                    style = AppTheme.type.headlineLg,
                    color = AppColors.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                )
                summary.youWon?.let { won ->
                    Text(
                        stringResource(if (won) Res.string.game_over_you_won else Res.string.game_over_you_lost),
                        style = AppTheme.type.titleMd,
                        color = if (won) AppColors.primary else AppColors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    reasonText(summary, session),
                    style = AppTheme.type.bodyLg,
                    color = AppColors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.sm),
                )

                SectionLabel(stringResource(Res.string.breakdown))
                Breakdown(summary)
                Hint(stringResource(Res.string.breakdown_objectives, summary.objectiveCities))
                summary.heaviestWinner?.let {
                    Hint(
                        stringResource(Res.string.heaviest_winner, sideName(it.side), it.objectiveCities),
                        color = AppColors.onSurface,
                    )
                }
                Spacer(Modifier.height(AppSpacing.xxl))
            }
            Column(Modifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.lg)) {
                PrimaryButton(stringResource(Res.string.menu_new_game), onNewGame)
                Spacer(Modifier.height(AppSpacing.sm))
                SecondaryButton(stringResource(Res.string.menu), onMenu, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Breakdown(summary: GameOverSummary) {
    val shape = RoundedCornerShape(AppRadii.lg)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.surfaceContainer)
            .border(1.dp, AppColors.outlineVariant, shape)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
    ) {
        BreakdownRow(
            first = {
                Text(
                    stringResource(Res.string.breakdown_side),
                    style = AppTheme.type.labelMd,
                    color = AppColors.onSurfaceVariant,
                )
            },
            counters = stringResource(Res.string.breakdown_counters),
            cities = stringResource(Res.string.breakdown_cities),
            header = true,
        )
        summary.shares.forEach { share ->
            RowDivider()
            BreakdownRow(
                first = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        SideSwatch(share.side)
                        Text(sideName(share.side), style = AppTheme.type.titleMd, color = AppColors.onSurface)
                    }
                },
                counters = share.countersInPlay.toString(),
                cities = share.objectiveCities.toString(),
            )
        }
    }
}

@Composable
private fun BreakdownRow(
    first: @Composable () -> Unit,
    counters: String,
    cities: String,
    header: Boolean = false,
) {
    val style = if (header) AppTheme.type.labelMd else AppTheme.type.bodyLg
    val color = if (header) AppColors.onSurfaceVariant else AppColors.onSurface
    Row(Modifier.fillMaxWidth().padding(vertical = AppSpacing.md), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) { first() }
        Text(counters, style = style, color = color, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
        Text(cities, style = style, color = color, textAlign = TextAlign.End, modifier = Modifier.width(80.dp))
    }
}

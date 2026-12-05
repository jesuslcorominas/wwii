package com.jesuslcorominas.wwii.ui.gameover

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
import com.jesuslcorominas.wwii.core.game.DrawReason
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.VictoryReason
import com.jesuslcorominas.wwii.ui.components.Hint
import com.jesuslcorominas.wwii.ui.components.PrimaryButton
import com.jesuslcorominas.wwii.ui.components.RowDivider
import com.jesuslcorominas.wwii.ui.components.ScreenHeader
import com.jesuslcorominas.wwii.ui.components.SecondaryButton
import com.jesuslcorominas.wwii.ui.components.SectionLabel
import com.jesuslcorominas.wwii.ui.components.SideSwatch
import com.jesuslcorominas.wwii.ui.components.joinedList
import com.jesuslcorominas.wwii.ui.components.label
import com.jesuslcorominas.wwii.ui.components.setupFacts
import com.jesuslcorominas.wwii.ui.components.sideName
import com.jesuslcorominas.wwii.ui.components.sideNames
import com.jesuslcorominas.wwii.ui.navigation.MenuFrame
import com.jesuslcorominas.wwii.ui.newgame.AiDifficulty
import com.jesuslcorominas.wwii.ui.newgame.GameSession
import com.jesuslcorominas.wwii.ui.newgame.label
import com.jesuslcorominas.wwii.ui.resources.Res
import com.jesuslcorominas.wwii.ui.resources.breakdown
import com.jesuslcorominas.wwii.ui.resources.breakdown_cities
import com.jesuslcorominas.wwii.ui.resources.breakdown_counters
import com.jesuslcorominas.wwii.ui.resources.breakdown_objectives
import com.jesuslcorominas.wwii.ui.resources.breakdown_side
import com.jesuslcorominas.wwii.ui.resources.game_ai_difficulty
import com.jesuslcorominas.wwii.ui.resources.game_ai_plays
import com.jesuslcorominas.wwii.ui.resources.game_over_draw
import com.jesuslcorominas.wwii.ui.resources.game_over_eyebrow
import com.jesuslcorominas.wwii.ui.resources.game_over_victory
import com.jesuslcorominas.wwii.ui.resources.game_over_you_lost
import com.jesuslcorominas.wwii.ui.resources.game_over_you_won
import com.jesuslcorominas.wwii.ui.resources.game_placeholder_body
import com.jesuslcorominas.wwii.ui.resources.game_placeholder_title
import com.jesuslcorominas.wwii.ui.resources.game_you_play
import com.jesuslcorominas.wwii.ui.resources.heaviest_winner
import com.jesuslcorominas.wwii.ui.resources.leave_to_menu
import com.jesuslcorominas.wwii.ui.resources.menu
import com.jesuslcorominas.wwii.ui.resources.menu_new_game
import com.jesuslcorominas.wwii.ui.resources.reason_annihilation
import com.jesuslcorominas.wwii.ui.resources.reason_campaign_over
import com.jesuslcorominas.wwii.ui.resources.reason_force_ratio
import com.jesuslcorominas.wwii.ui.resources.reason_hold_all_cities
import com.jesuslcorominas.wwii.ui.resources.reason_hold_cities_at_end
import com.jesuslcorominas.wwii.ui.resources.reason_simultaneous_victory
import com.jesuslcorominas.wwii.ui.resources.reason_surrender
import com.jesuslcorominas.wwii.ui.resources.rules_changed
import com.jesuslcorominas.wwii.ui.theme.AppColors
import com.jesuslcorominas.wwii.ui.theme.AppRadii
import com.jesuslcorominas.wwii.ui.theme.AppSpacing
import com.jesuslcorominas.wwii.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The game destination until the board is in: what was set up, and the way back to the menu. The board
 * takes its place and calls the game over with the final state.
 */
@Composable
internal fun GamePlaceholderScreen(
    session: GameSession,
    onLeave: () -> Unit,
) {
    val difficulty = stringResource(AiDifficulty.ofProfile(session.aiProfileId).label())
    val aiSides = session.sides.filter { it !in session.yourSides }
    // The game destination rotates (ADR 0007); only the menus stay in portrait on phones.
    MenuFrame(lockPortrait = false) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xxl),
        ) {
            ScreenHeader(stringResource(Res.string.game_placeholder_title), onLeave)
            Hint(stringResource(Res.string.game_placeholder_body))
            SectionLabel(session.context.setup.name)
            Text(setupFacts(session.context.setup), style = AppTheme.type.bodyLg, color = AppColors.onSurface)
            Text(session.rules.base.name, style = AppTheme.type.titleLg, color = AppColors.onSurface)
            if (session.rules.changedBlocks.isNotEmpty()) {
                val changes =
                    joinedList(
                        session.rules.changedBlocks.keys
                            .map { stringResource(it.label()) },
                    )
                Hint(stringResource(Res.string.rules_changed, changes), color = AppColors.warning)
            }
            Spacer(Modifier.height(AppSpacing.lg))
            Text(
                stringResource(Res.string.game_you_play, sideNames(session.sides.filter { it in session.yourSides })),
                style = AppTheme.type.bodyLg,
                color = AppColors.onSurface,
            )
            if (aiSides.isNotEmpty()) {
                Text(
                    stringResource(Res.string.game_ai_plays, sideNames(aiSides)),
                    style = AppTheme.type.bodyLg,
                    color = AppColors.onSurface,
                )
                Text(
                    stringResource(Res.string.game_ai_difficulty, difficulty),
                    style = AppTheme.type.bodyLg,
                    color = AppColors.onSurface,
                )
            }
            Spacer(Modifier.height(AppSpacing.xxxl))
            PrimaryButton(stringResource(Res.string.leave_to_menu), onLeave)
        }
    }
}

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

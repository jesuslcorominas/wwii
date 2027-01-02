package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.ui.components.RowDivider
import com.jesuslcorominas.mesademando.ui.components.SideSwatch
import com.jesuslcorominas.mesademando.ui.components.phraseText
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.components.sideNames
import com.jesuslcorominas.mesademando.ui.navigation.escapeAsBack
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.breakdown_objectives
import com.jesuslcorominas.mesademando.ui.resources.details_goal
import com.jesuslcorominas.mesademando.ui.resources.details_rule
import com.jesuslcorominas.mesademando.ui.resources.details_shared_goal
import com.jesuslcorominas.mesademando.ui.resources.details_title
import com.jesuslcorominas.mesademando.ui.resources.game_over_turn
import com.jesuslcorominas.mesademando.ui.resources.heaviest_winner
import com.jesuslcorominas.mesademando.ui.resources.hud_close
import com.jesuslcorominas.mesademando.ui.resources.objectives_counters
import com.jesuslcorominas.mesademando.ui.resources.objectives_total
import com.jesuslcorominas.mesademando.ui.resources.rule_annihilation
import com.jesuslcorominas.mesademando.ui.resources.rule_end_goal
import com.jesuslcorominas.mesademando.ui.resources.rule_force_ratio
import com.jesuslcorominas.mesademando.ui.resources.rule_key_cities
import com.jesuslcorominas.mesademando.ui.resources.rule_surrender
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * «More information»: the rule that ended the game, how it was met and what each side was left with. It closes
 * with its button, a tap outside, back and Esc, as every dialog of the app.
 */
@Composable
internal fun GameOverDetails(
    report: GameOverReport,
    onClose: () -> Unit,
) {
    val close = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onClose,
        // As in the app, Esc acts on its release: one press closes the details and does not reach the screen below.
        modifier =
            Modifier.onPreviewKeyEvent { event ->
                escapeAsBack(event.key, event.type, canGoBack = true) {
                    onClose()
                    true
                }
            },
        title = {
            Text(
                stringResource(Res.string.details_title),
                style = AppTheme.type.headlineMd,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) { Facts(report) }
        },
        confirmButton = {
            // Inside, once the dialog exists: the keyboard starts in it.
            LaunchedEffect(Unit) { close.requestFocus() }
            TextButton(onClose, Modifier.heightIn(min = AppSpacing.touchTarget).focusRequester(close)) {
                Text(stringResource(Res.string.hud_close), color = AppColors.primary)
            }
        },
        containerColor = AppColors.surfaceContainerHigh,
        titleContentColor = AppColors.onSurface,
        textContentColor = AppColors.onSurfaceVariant,
    )
}

@Composable
private fun Facts(report: GameOverReport) {
    Text(stringResource(Res.string.game_over_turn, report.turn), style = AppTheme.type.labelMd)
    report.rule?.let {
        Text(
            stringResource(Res.string.details_rule, stringResource(it.label())),
            style = AppTheme.type.titleMd,
            color = AppColors.onSurface,
        )
    }
    report.reasons.forEach { Text(phraseText(it), style = AppTheme.type.bodyMd, color = AppColors.onSurface) }
    Column {
        report.sides.forEach { side ->
            RowDivider()
            SideRow(side)
        }
        RowDivider()
    }
    Text(stringResource(Res.string.breakdown_objectives, report.objectiveCities), style = AppTheme.type.bodyMd)
    report.sharedGoals.forEach {
        Text(stringResource(Res.string.details_shared_goal, sideNames(it)), style = AppTheme.type.bodyMd)
    }
    report.heaviestWinner?.let { (side, cities) ->
        Text(stringResource(Res.string.heaviest_winner, sideName(side), cities), style = AppTheme.type.bodyMd)
    }
}

/** A side with its figures below, so they fit with any text size; a screen reader reads it as one. */
@Composable
private fun SideRow(side: SideReport) {
    val figures =
        listOfNotNull(
            pluralStringResource(Res.plurals.objectives_counters, side.counters, side.counters),
            pluralStringResource(Res.plurals.objectives_total, side.cities, side.cities),
            side.goal?.let { stringResource(Res.string.details_goal, it) },
        )
    Row(
        Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        SideSwatch(side.side)
        Column {
            Text(sideName(side.side), style = AppTheme.type.labelLg, color = AppColors.onSurface)
            Text(figures.joinToString(" · "), style = AppTheme.type.bodyMd)
        }
    }
}

/** Name of the rule, the same «How to win» gives it. */
private fun VictoryReason.label(): StringResource =
    when (this) {
        VictoryReason.SURRENDER -> Res.string.rule_surrender
        VictoryReason.ANNIHILATION -> Res.string.rule_annihilation
        VictoryReason.FORCE_RATIO -> Res.string.rule_force_ratio
        VictoryReason.HOLD_ALL_CITIES -> Res.string.rule_key_cities
        VictoryReason.HOLD_CITIES_AT_END -> Res.string.rule_end_goal
    }

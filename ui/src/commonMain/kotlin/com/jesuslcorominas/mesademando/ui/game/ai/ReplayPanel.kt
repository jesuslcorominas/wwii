package com.jesuslcorominas.mesademando.ui.game.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.ui.board.play.TurnReplay
import com.jesuslcorominas.mesademando.ui.board.play.historyLineText
import com.jesuslcorominas.mesademando.ui.components.PrimaryButton
import com.jesuslcorominas.mesademando.ui.components.SecondaryButton
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.game.hud.phaseName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.ai_progress
import com.jesuslcorominas.mesademando.ui.resources.ai_progress_description
import com.jesuslcorominas.mesademando.ui.resources.ai_turn_title
import com.jesuslcorominas.mesademando.ui.resources.hud_close
import com.jesuslcorominas.mesademando.ui.resources.replay_again
import com.jesuslcorominas.mesademando.ui.resources.replay_ended
import com.jesuslcorominas.mesademando.ui.resources.replay_pause
import com.jesuslcorominas.mesademando.ui.resources.replay_preparing
import com.jesuslcorominas.mesademando.ui.resources.replay_read_only
import com.jesuslcorominas.mesademando.ui.resources.replay_resume
import com.jesuslcorominas.mesademando.ui.resources.replay_title
import com.jesuslcorominas.mesademando.ui.resources.turn_next
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The replay of the turn of the others as the game HUD takes it: the [replay] (null while it is worked out), the
 * step on the board ([shown], counted from 0; -1 before the first), whether the person paused it, whether it
 * reached its end and whether a step waits for «next».
 */
internal class ReplayUi(
    val replay: TurnReplay?,
    val shown: Int,
    val paused: Boolean,
    val ended: Boolean,
    val awaitingNext: Boolean,
    val onPause: (Boolean) -> Unit,
    val onNext: () -> Unit,
    val onAgain: () -> Unit,
    val onClose: () -> Unit,
)

/**
 * The panel of the replay: «close» in its heading, whose turn and which phase the step on the board is in, how far
 * the replay has gone, the lines of the history that step told, and the pace ([PaceMenu]).
 */
@Composable
internal fun ColumnScope.ReplayPanel(
    context: GameContext,
    ui: ReplayUi,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.replay_title),
            style = AppTheme.type.headlineMd,
            color = AppColors.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(ui.onClose, Modifier.heightIn(min = AppSpacing.touchTarget)) {
            Text(stringResource(Res.string.hud_close), color = AppColors.primary)
        }
    }
    val replay = ui.replay
    if (replay == null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            CircularProgressIndicator(Modifier.size(SPINNER.dp), color = AppColors.primary, strokeWidth = 2.dp)
            Text(stringResource(Res.string.replay_preparing), style = AppTheme.type.bodyMd, color = AppColors.onSurface)
        }
        return
    }
    val index = ui.shown.coerceIn(0, replay.steps.lastIndex)
    val done = ui.shown + 1
    val total = replay.steps.size
    val phase = phaseName(replay.phaseOf(index))
    // As in the turn of the AI, the pace stays at the top of the panel, by whose turn it is.
    FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.ai_turn_title, sideName(replay.sideOf(index))),
            style = AppTheme.type.titleSm,
            color = AppColors.onSurface,
            modifier = Modifier.padding(end = AppSpacing.sm),
        )
        PaceMenu()
    }
    val description = stringResource(Res.string.ai_progress_description, phase, done, total)
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Text(phase, style = AppTheme.type.bodyMd, color = AppColors.onSurface, modifier = Modifier.weight(1f))
            Text(
                stringResource(Res.string.ai_progress, done, total),
                style = AppTheme.type.bodyMd,
                color = AppColors.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { done.toFloat() / total.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth(),
            color = AppColors.primary,
            trackColor = AppColors.surfaceContainerHigh,
        )
    }
    if (ui.shown >= 0) {
        for (line in replay.lines[index]) {
            Text(historyLineText(context, line), style = AppTheme.type.bodyMd, color = AppColors.onSurface)
        }
    }
    if (ui.ended) {
        Text(stringResource(Res.string.replay_ended), style = AppTheme.type.labelLg, color = AppColors.onSurface)
    }
    Text(stringResource(Res.string.replay_read_only), style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
}

/**
 * The foot of the replay: pause or resume and «next» (while paused, or while a step waits for it), and, at the end,
 * play it again.
 */
@Composable
internal fun ReplayFooter(ui: ReplayUi) {
    if (ui.replay == null) return
    if (ui.ended) {
        PrimaryButton(stringResource(Res.string.replay_again), ui.onAgain)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        SecondaryButton(
            stringResource(if (ui.paused) Res.string.replay_resume else Res.string.replay_pause),
            { ui.onPause(!ui.paused) },
            Modifier.weight(1f),
        )
        PrimaryButton(
            stringResource(Res.string.turn_next),
            ui.onNext,
            Modifier.weight(1f),
            enabled = ui.paused || ui.awaitingNext,
        )
    }
}

private const val SPINNER = 18

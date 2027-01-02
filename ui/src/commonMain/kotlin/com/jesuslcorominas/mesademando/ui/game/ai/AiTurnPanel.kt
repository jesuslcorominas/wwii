package com.jesuslcorominas.mesademando.ui.game.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.ui.components.PrimaryButton
import com.jesuslcorominas.mesademando.ui.components.SecondaryButton
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.game.hud.entryText
import com.jesuslcorominas.mesademando.ui.game.hud.phaseName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.ai_moved
import com.jesuslcorominas.mesademando.ui.resources.ai_placed
import com.jesuslcorominas.mesademando.ui.resources.ai_plays
import com.jesuslcorominas.mesademando.ui.resources.ai_plays_empty
import com.jesuslcorominas.mesademando.ui.resources.ai_progress
import com.jesuslcorominas.mesademando.ui.resources.ai_progress_description
import com.jesuslcorominas.mesademando.ui.resources.ai_read_only
import com.jesuslcorominas.mesademando.ui.resources.ai_skip
import com.jesuslcorominas.mesademando.ui.resources.ai_thinking
import com.jesuslcorominas.mesademando.ui.resources.ai_turn_title
import com.jesuslcorominas.mesademando.ui.resources.turn_next
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The panel of the «AI turn» layer (mock `TurnoIA`): whose turn it is, what the AI is doing in which phase
 * with how many of its plays are on the board, the pace of the turn ([PaceMenu]) and the [plays] of its turn so
 * far, phase by phase.
 */
@Composable
internal fun ColumnScope.AiTurnPanel(
    context: GameContext,
    activity: AiActivity,
    plays: List<AiPlay>,
) {
    // The pace goes by the title, at the top of the panel, which is short on a phone in portrait: it is never
    // scrolled out of sight. Under the title when both do not fit.
    FlowRow(verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.ai_turn_title, sideName(activity.side)),
            style = AppTheme.type.headlineMd,
            color = AppColors.onSurface,
            modifier = Modifier.padding(end = AppSpacing.sm).semantics { heading() },
        )
        PaceMenu()
    }
    AiStatus(activity)
    Text(
        stringResource(Res.string.ai_plays).uppercase(),
        style = AppTheme.type.labelSm,
        color = AppColors.onSurfaceVariant,
        modifier = Modifier.padding(top = AppSpacing.sm).semantics { heading() },
    )
    if (plays.isEmpty()) {
        Text(
            stringResource(Res.string.ai_plays_empty),
            style = AppTheme.type.bodyMd,
            color = AppColors.onSurfaceVariant,
        )
    }
    for (play in plays) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            Text(
                phaseName(play.phase),
                style = AppTheme.type.bodyMd,
                color = AppColors.onSurfaceVariant,
                modifier = Modifier.width(PHASE_COLUMN.dp),
            )
            Text(playText(context, play), style = AppTheme.type.bodyMd, color = AppColors.onSurface)
        }
    }
}

/**
 * The foot of the panel in the AI's turn: the board only answers looking, and the AI can be hurried. Step by step,
 * «next» shows the next play while one waits for it.
 */
@Composable
internal fun AiTurnFooter(ai: AiTurnUi) {
    Text(stringResource(Res.string.ai_read_only), style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
    if (ai.awaitingNext) PrimaryButton(stringResource(Res.string.turn_next), ai.onNext)
    SecondaryButton(stringResource(Res.string.ai_skip), ai.onSkip, Modifier.fillMaxWidth())
}

@Composable
private fun AiStatus(activity: AiActivity) {
    val phase = phaseName(activity.phase)
    val playing = activity as? AiActivity.Playing
    val label = if (playing == null) stringResource(Res.string.ai_thinking) else phase
    val description =
        if (playing == null) {
            "$phase: ${stringResource(Res.string.ai_thinking)}"
        } else {
            stringResource(Res.string.ai_progress_description, phase, playing.done, playing.total)
        }
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            CircularProgressIndicator(Modifier.size(SPINNER.dp), color = AppColors.primary, strokeWidth = 2.dp)
            Text(label, style = AppTheme.type.titleSm, color = AppColors.onSurface, modifier = Modifier.weight(1f))
            if (playing != null) {
                Text(
                    stringResource(Res.string.ai_progress, playing.done, playing.total),
                    style = AppTheme.type.bodyMd,
                    color = AppColors.onSurfaceVariant,
                )
            }
        }
        if (playing == null) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth(),
                color = AppColors.primary,
                trackColor = AppColors.surfaceContainerHigh,
            )
        } else {
            LinearProgressIndicator(
                progress = { playing.done.toFloat() / playing.total.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth(),
                color = AppColors.primary,
                trackColor = AppColors.surfaceContainerHigh,
            )
        }
    }
}

@Composable
private fun playText(
    context: GameContext,
    play: AiPlay,
): String =
    when (play) {
        is AiPlay.Placed -> stringResource(Res.string.ai_placed, play.counters)
        is AiPlay.Moved -> stringResource(Res.string.ai_moved, play.counters)
        is AiPlay.Told -> entryText(context, play.entry)
    }

private const val PHASE_COLUMN = 104

private const val SPINNER = 18

/**
 * The «AI turn» layer as the game HUD takes it: what the AI is doing, how to hurry it and, step by step, whether a
 * play waits for «next» ([awaitingNext], [onNext]).
 */
internal class AiTurnUi(
    val activity: AiActivity,
    val onSkip: () -> Unit,
    val awaitingNext: Boolean = false,
    val onNext: () -> Unit = {},
)

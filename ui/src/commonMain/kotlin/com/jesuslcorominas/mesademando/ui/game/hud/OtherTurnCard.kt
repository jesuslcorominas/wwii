package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.ui.board.play.OtherTurn
import com.jesuslcorominas.mesademando.ui.board.play.SideTally
import com.jesuslcorominas.mesademando.ui.board.play.historyLineText
import com.jesuslcorominas.mesademando.ui.components.SecondaryButton
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.ai_moved
import com.jesuslcorominas.mesademando.ui.resources.ai_placed
import com.jesuslcorominas.mesademando.ui.resources.ai_turn_title
import com.jesuslcorominas.mesademando.ui.resources.hud_close
import com.jesuslcorominas.mesademando.ui.resources.other_turn_combats
import com.jesuslcorominas.mesademando.ui.resources.other_turn_detail
import com.jesuslcorominas.mesademando.ui.resources.other_turn_eliminated
import com.jesuslcorominas.mesademando.ui.resources.other_turn_lost
import com.jesuslcorominas.mesademando.ui.resources.other_turn_nothing
import com.jesuslcorominas.mesademando.ui.resources.other_turn_title
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * What the sides that do not play here did since one that does played last ([turn]): what each one did, counted,
 * and the places that changed hands. It stays until it is closed ([onClose]); «see details» opens the history
 * ([onDetail]), where those turns are on top and open. It does not take the map or the phase button.
 */
@Composable
internal fun OtherTurnCard(
    context: GameContext,
    turn: OtherTurn,
    onDetail: () -> Unit,
    onClose: () -> Unit,
) {
    val shape = RoundedCornerShape(AppRadii.md)
    Column(
        Modifier
            .fillMaxWidth()
            .background(AppColors.surfaceContainerHigh, shape)
            .border(1.dp, AppColors.outlineVariant, shape)
            .padding(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Text(
            stringResource(Res.string.other_turn_title),
            style = AppTheme.type.titleMd,
            color = AppColors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Column(
            Modifier.heightIn(max = MAX_BODY).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            for (side in turn.sides) Tally(side)
            for (change in turn.changes) {
                Text(historyLineText(context, change), style = AppTheme.type.bodyMd, color = AppColors.onSurface)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            SecondaryButton(stringResource(Res.string.other_turn_detail), onDetail, Modifier.weight(1f))
            SecondaryButton(stringResource(Res.string.hud_close), onClose, Modifier.weight(1f))
        }
    }
}

/** What one side did: whose turn it was and its figures, only those that are not zero. */
@Composable
private fun Tally(tally: SideTally) {
    Text(
        stringResource(Res.string.ai_turn_title, sideName(tally.side)),
        style = AppTheme.type.labelLg,
        color = AppColors.onSurface,
    )
    val facts =
        listOfNotNull(
            tally.moved.takeIf { it > 0 }?.let { stringResource(Res.string.ai_moved, it) },
            tally.placed.takeIf { it > 0 }?.let { stringResource(Res.string.ai_placed, it) },
            tally.combats.takeIf { it > 0 }?.let { stringResource(Res.string.other_turn_combats, it, tally.won) },
            tally.lost.takeIf { it > 0 }?.let { stringResource(Res.string.other_turn_lost, it) },
            tally.eliminated.takeIf { it > 0 }?.let { stringResource(Res.string.other_turn_eliminated, it) },
        ).ifEmpty { listOf(stringResource(Res.string.other_turn_nothing)) }
    for (fact in facts) Text(fact, style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant)
}

/** The most the figures take before they scroll, so the summary under the card keeps some room. */
private val MAX_BODY = 200.dp

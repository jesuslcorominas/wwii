package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.move_cancel
import com.jesuslcorominas.mesademando.ui.resources.phase_confirm_dont_ask
import com.jesuslcorominas.mesademando.ui.resources.phase_confirm_ok
import com.jesuslcorominas.mesademando.ui.resources.phase_confirm_text
import com.jesuslcorominas.mesademando.ui.resources.phase_confirm_title
import com.jesuslcorominas.mesademando.ui.resources.phase_end_turn
import com.jesuslcorominas.mesademando.ui.resources.phase_next
import com.jesuslcorominas.mesademando.ui.resources.phase_pending_unmoved
import com.jesuslcorominas.mesademando.ui.resources.phase_refused
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppComponentSizes
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The «next phase» button (DESIGN: brass outline, `warning` text, «→», with what is pending under it). With
 * [pending] counters and [confirm] on, it asks first; the dialog's «do not ask again» calls [onStopAsking].
 * [pending] is what the text under the button says; a tap decides with [pendingNow], what is pending at that
 * moment, which the dialog tells.
 * [refused] says the last tap could not close the phase. [pendingText] and [confirmText] say what is pending
 * (counters not moved, by default).
 */
@Composable
internal fun PhaseButton(
    next: NextStop,
    pending: Int,
    confirm: Boolean,
    enabled: Boolean,
    refused: Boolean,
    onAdvance: () -> Unit,
    onStopAsking: () -> Unit,
    modifier: Modifier = Modifier,
    pendingNow: () -> Int = { pending },
    pendingText: PluralStringResource = Res.plurals.phase_pending_unmoved,
    confirmText: PluralStringResource = Res.plurals.phase_confirm_text,
) {
    // What was pending when the tap asked (0: not asking).
    var asking by remember { mutableIntStateOf(0) }
    val label =
        when (next) {
            is NextStop.Phase -> stringResource(Res.string.phase_next, phaseName(next.phase).lowercase())
            NextStop.EndOfTurn -> stringResource(Res.string.phase_end_turn)
        }
    val shape = RoundedCornerShape(AppRadii.md)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentSizes["button-primary.height"])
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .clip(shape)
                .border(1.5.dp, AppColors.primary, shape)
                .clickable(enabled = enabled, role = Role.Button) {
                    val now = if (confirm) pendingNow() else 0
                    if (now > 0) asking = now else onAdvance()
                }.padding(horizontal = AppSpacing.lg),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = AppTheme.type.titleMd, color = AppColors.warning, textAlign = TextAlign.Center)
        }
        when {
            refused ->
                Text(stringResource(Res.string.phase_refused), style = AppTheme.type.bodySm, color = AppColors["error"])
            pending > 0 ->
                Text(
                    pluralStringResource(pendingText, pending, pending),
                    style = AppTheme.type.bodySm,
                    color = AppColors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
        }
    }
    if (asking > 0) {
        PendingDialog(
            pending = asking,
            text = confirmText,
            onConfirm = { stopAsking ->
                asking = 0
                if (stopAsking) onStopAsking()
                onAdvance()
            },
            onCancel = { asking = 0 },
        )
    }
}

@Composable
private fun PendingDialog(
    pending: Int,
    text: PluralStringResource,
    onConfirm: (stopAsking: Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    var stopAsking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(Res.string.phase_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                Text(pluralStringResource(text, pending, pending))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.touchTarget)
                        .toggleable(stopAsking, role = Role.Checkbox) { stopAsking = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = stopAsking,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = AppColors.primary),
                    )
                    Text(stringResource(Res.string.phase_confirm_dont_ask), Modifier.padding(start = AppSpacing.sm))
                }
            }
        },
        confirmButton = { TextButton({ onConfirm(stopAsking) }) { Text(stringResource(Res.string.phase_confirm_ok)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(Res.string.move_cancel)) } },
    )
}

private const val DISABLED_ALPHA = 0.4f

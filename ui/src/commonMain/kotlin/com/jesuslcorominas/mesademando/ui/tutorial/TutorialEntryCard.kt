package com.jesuslcorominas.mesademando.ui.tutorial

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.tut_card_completed
import com.jesuslcorominas.mesademando.ui.resources.tut_card_label
import com.jesuslcorominas.mesademando.ui.resources.tut_card_steps
import com.jesuslcorominas.mesademando.ui.resources.tut_card_summary
import com.jesuslcorominas.mesademando.ui.resources.tut_card_title
import com.jesuslcorominas.mesademando.ui.resources.tut_restart
import com.jesuslcorominas.mesademando.ui.resources.tut_step_of
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * «Learn by playing» card (mock `Tutorial`) of the guided game on [scenario], with [steps] steps. [furthest] is
 * the furthest one reached, 0 if it was never started. Pressing it goes on where the guide was left; with a guide
 * left half way it also offers to start it again from the first step ([onRestart]).
 */
@Composable
internal fun TutorialEntryCard(
    scenario: String,
    steps: Int,
    furthest: Int,
    completed: Boolean,
    onClick: () -> Unit,
    onRestart: () -> Unit = {},
) {
    val reached = furthest.coerceAtMost(steps)
    val shape = RoundedCornerShape(AppRadii.lg)
    Column(
        Modifier
            .padding(top = AppSpacing.sm)
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.surfaceContainer)
            .border(1.dp, AppColors.primary, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Text(
            stringResource(Res.string.tut_card_label).uppercase(),
            style = AppTheme.type.labelSm,
            color = AppColors.onSurfaceVariant,
        )
        Text(
            stringResource(Res.string.tut_card_title, scenario),
            style = AppTheme.type.titleLg,
            color = AppColors.onSurface,
        )
        Text(
            stringResource(Res.string.tut_card_summary),
            style = AppTheme.type.bodySm,
            color = AppColors.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            LinearProgressIndicator(
                progress = { if (completed) 1f else reached.toFloat() / steps },
                modifier = Modifier.weight(1f),
                color = AppColors.primary,
                trackColor = AppColors.outlineVariant,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Text(
                when {
                    completed -> stringResource(Res.string.tut_card_completed)
                    reached == 0 -> stringResource(Res.string.tut_card_steps, steps)
                    else -> stringResource(Res.string.tut_step_of, reached, steps)
                },
                style = AppTheme.type.labelMd,
                color = AppColors.onSurfaceVariant,
            )
        }
        if (reached > 1 && !completed) {
            TextButton(
                onClick = onRestart,
                modifier = Modifier.heightIn(min = AppSpacing.touchTarget),
                contentPadding = PaddingValues(horizontal = AppSpacing.xs),
            ) {
                Text(stringResource(Res.string.tut_restart))
            }
        }
    }
}

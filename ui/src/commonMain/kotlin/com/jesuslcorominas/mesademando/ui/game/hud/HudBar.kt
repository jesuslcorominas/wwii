package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.components.SideSwatch
import com.jesuslcorominas.mesademando.ui.components.joinedList
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.ai_busy
import com.jesuslcorominas.mesademando.ui.resources.hud_ai_turn
import com.jesuslcorominas.mesademando.ui.resources.hud_counters
import com.jesuslcorominas.mesademando.ui.resources.hud_counters_description
import com.jesuslcorominas.mesademando.ui.resources.hud_deployment
import com.jesuslcorominas.mesademando.ui.resources.hud_phase_active
import com.jesuslcorominas.mesademando.ui.resources.hud_phase_done
import com.jesuslcorominas.mesademando.ui.resources.hud_side_count
import com.jesuslcorominas.mesademando.ui.resources.hud_side_turn
import com.jesuslcorominas.mesademando.ui.resources.hud_turn
import com.jesuslcorominas.mesademando.ui.resources.hud_turn_of
import com.jesuslcorominas.mesademando.ui.resources.hud_your_turn
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** Height of the top bar in landscape (`hud-bar.height`). */
private val BAR_HEIGHT = 44.dp

/**
 * The top bar of the game (DESIGN, «HUD»): the slot of the game menu, turn and months, the active side and
 * who plays it, the phases of its turn and the counters of each side. [compact] is the bar of the portrait board,
 * of three lines or four. [menu] fills the 44 dp slot of the game menu button; [onCounters] opens the objectives.
 * [busy] turns on the activity indicator next to the side, while the AI plays it.
 */
@Composable
internal fun HudBar(
    model: HudModel,
    compact: Boolean,
    onCounters: () -> Unit,
    modifier: Modifier = Modifier,
    menu: @Composable () -> Unit = {},
    busy: Boolean = false,
) {
    Column(modifier.fillMaxWidth().background(AppColors["surface-container"])) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = BAR_HEIGHT).padding(end = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Box(Modifier.size(AppSpacing.touchTarget), contentAlignment = Alignment.Center) { menu() }
            if (compact) {
                Column(Modifier.weight(1f).padding(vertical = AppSpacing.xs)) {
                    Text(
                        listOfNotNull(turnText(model), model.period?.let { periodText(it) }).joinToString(" · "),
                        style = AppTheme.type.titleSm,
                        color = AppColors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // The counters go next to the side and who plays it while both fit, and on a line of their own
                    // when they do not, so the side is never the part cut off.
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(
                            Modifier.align(Alignment.CenterVertically),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (busy) Busy(Modifier.padding(end = AppSpacing.xs))
                            SideSwatch(model.activeSide, size = 12.dp)
                            Text(
                                stringResource(Res.string.hud_side_turn, sideName(model.activeSide), whoText(model)),
                                style = AppTheme.type.bodySm,
                                color = AppColors.onSurfaceVariant,
                                modifier = Modifier.padding(start = AppSpacing.xs),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Counters(model, onCounters, label = false)
                    }
                    // Every phase of the turn, as in landscape, on a line of its own.
                    PhaseStrip(model, Modifier.fillMaxWidth().padding(bottom = AppSpacing.xs))
                }
            } else {
                Column {
                    Text(turnText(model), style = AppTheme.type.titleSm, color = AppColors.onSurface, maxLines = 1)
                    model.period?.let {
                        Text(
                            periodText(it),
                            style = AppTheme.type.bodySm,
                            color = AppColors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                SideChip(model, busy)
                PhaseStrip(model, Modifier.weight(1f))
                Counters(model, onCounters, label = true)
            }
        }
        HorizontalDivider(color = AppColors.outlineVariant)
    }
}

@Composable
private fun turnText(model: HudModel): String =
    when {
        model.isDeployment -> stringResource(Res.string.hud_deployment)
        model.lastTurn == null -> stringResource(Res.string.hud_turn, model.turn)
        else -> stringResource(Res.string.hud_turn_of, model.turn, model.lastTurn)
    }

@Composable
private fun whoText(model: HudModel): String =
    stringResource(if (model.yours) Res.string.hud_your_turn else Res.string.hud_ai_turn)

@Composable
private fun SideChip(
    model: HudModel,
    busy: Boolean,
) {
    Row(
        Modifier
            .background(AppColors.surfaceContainerHigh, RoundedCornerShape(AppRadii.full))
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        if (busy) Busy()
        SideSwatch(model.activeSide, size = 14.dp)
        Text(
            stringResource(Res.string.hud_side_turn, sideName(model.activeSide), whoText(model)),
            style = AppTheme.type.labelLg,
            color = AppColors.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun PhaseStrip(
    model: HudModel,
    modifier: Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        for (step in model.phases) {
            val name = phaseName(step.phase)
            val active = step.status == PhaseStatus.ACTIVE
            val description =
                when (step.status) {
                    PhaseStatus.DONE -> stringResource(Res.string.hud_phase_done, name)
                    PhaseStatus.ACTIVE -> stringResource(Res.string.hud_phase_active, name)
                    PhaseStatus.TO_COME -> name
                }
            Text(
                if (step.status == PhaseStatus.DONE) "$name ✓" else name,
                style = AppTheme.type.labelLg,
                color = if (active) AppColors.onPrimary else AppColors.onSurfaceVariant,
                maxLines = 1,
                modifier =
                    Modifier
                        .semantics { contentDescription = description }
                        .then(
                            if (active) {
                                Modifier.background(AppColors.primary, RoundedCornerShape(AppRadii.sm))
                            } else {
                                Modifier
                            },
                        ).padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            )
        }
    }
}

@Composable
private fun Counters(
    model: HudModel,
    onClick: () -> Unit,
    label: Boolean,
) {
    val counts = model.counters.map { stringResource(Res.string.hud_side_count, sideName(it.side), it.counters) }
    val description = stringResource(Res.string.hud_counters_description, joinedList(counts))
    Row(
        Modifier
            .heightIn(min = AppSpacing.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        if (label) {
            Text(
                stringResource(Res.string.hud_counters),
                style = AppTheme.type.labelLg,
                color = AppColors.onSurfaceVariant,
            )
        }
        for (count in model.counters) {
            SideSwatch(count.side, size = 12.dp)
            Text(
                count.counters.toString(),
                style = AppTheme.type.labelLg,
                color = AppColors.onSurface,
                modifier = Modifier.width(IntrinsicCounterWidth),
            )
        }
    }
}

/** Room for a three-digit count, so the bar does not jump when a count changes. */
private val IntrinsicCounterWidth = 28.dp

/** The indicator of the AI at work, next to the side it plays. */
@Composable
private fun Busy(modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.ai_busy)
    CircularProgressIndicator(
        modifier.size(BUSY_SIZE).semantics { contentDescription = description },
        color = AppColors.primary,
        strokeWidth = 2.dp,
    )
}

private val BUSY_SIZE = 14.dp

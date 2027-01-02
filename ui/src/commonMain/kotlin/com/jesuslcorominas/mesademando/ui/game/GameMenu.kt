package com.jesuslcorominas.mesademando.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.components.RowDivider
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.game_exit
import com.jesuslcorominas.mesademando.ui.resources.game_menu
import com.jesuslcorominas.mesademando.ui.resources.game_menu_close
import com.jesuslcorominas.mesademando.ui.resources.game_menu_title
import com.jesuslcorominas.mesademando.ui.resources.game_not_saved
import com.jesuslcorominas.mesademando.ui.resources.game_save
import com.jesuslcorominas.mesademando.ui.resources.game_save_failed
import com.jesuslcorominas.mesademando.ui.resources.game_save_failed_full
import com.jesuslcorominas.mesademando.ui.resources.rb_menu_entry
import com.jesuslcorominas.mesademando.ui.resources.save_vs_ai
import com.jesuslcorominas.mesademando.ui.saves.SaveProblem
import com.jesuslcorominas.mesademando.ui.saves.SaveStatus
import com.jesuslcorominas.mesademando.ui.saves.SavedAgo
import com.jesuslcorominas.mesademando.ui.saves.savedAgoText
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Button that opens the game menu (three lines, 44 dp), in the slot the HUD bar keeps for it.
 */
@Composable
internal fun GameMenuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.game_menu)
    val shape = RoundedCornerShape(AppRadii.md)
    Box(
        modifier
            .size(AppSpacing.touchTarget)
            .clip(shape)
            .background(AppColors.surfaceContainer.copy(alpha = BUTTON_ALPHA))
            .border(1.dp, AppColors.outlineVariant, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Lines(AppColors.onSurface)
    }
}

/**
 * The game menu (mock `MenuPartida`): a side panel over the board with the campaign, «Save game» with when
 * it was last saved (or that it failed), «Rules» ([onRules], when given) and «Exit to main menu», which saves
 * first. A game that is never saved has a null [onSave] and no «Save game». Objectives, settings and surrender
 * come with their issues. Tapping outside the panel closes it.
 */
@Composable
internal fun BoxScope.GameMenu(
    session: GameSession,
    status: SaveStatus,
    now: Long,
    onSave: (() -> Unit)?,
    onExit: () -> Unit,
    onClose: () -> Unit,
    onRules: (() -> Unit)? = null,
) {
    Box(
        Modifier
            .matchParentSize()
            .background(AppColors.background.copy(alpha = SCRIM_ALPHA))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            ),
    )
    Column(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .width(PANEL_WIDTH.dp)
            .background(AppColors.surfaceContainer)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .safeDrawingPadding()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.game_menu_title),
                style = AppTheme.type.headlineMd,
                color = AppColors.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            val close = stringResource(Res.string.game_menu_close)
            Box(
                Modifier
                    .size(AppSpacing.touchTarget)
                    .clip(RoundedCornerShape(AppRadii.md))
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = close },
                contentAlignment = Alignment.Center,
            ) { Cross(AppColors.onSurface) }
        }
        Text(subtitle(session), style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
        Column {
            if (onSave != null) {
                MenuRow(
                    stringResource(Res.string.game_save),
                    statusText(status, now),
                    onSave,
                    statusIsError = status is SaveStatus.Failed,
                )
                if (onRules != null) RowDivider()
            }
            if (onRules != null) {
                MenuRow(stringResource(Res.string.rb_menu_entry), null, onRules)
            }
            RowDivider()
            MenuRow(stringResource(Res.string.game_exit), null, onExit)
        }
    }
}

@Composable
private fun subtitle(session: GameSession): String {
    val name = session.context.setup.name
    return if (session.seats
            .sidesOf(
                GameSession.AI,
            ).isEmpty()
    ) {
        name
    } else {
        "$name · ${stringResource(Res.string.save_vs_ai)}"
    }
}

@Composable
private fun statusText(
    status: SaveStatus,
    now: Long,
): String =
    when (status) {
        SaveStatus.NotYet -> stringResource(Res.string.game_not_saved)
        is SaveStatus.Saved -> savedAgoText(SavedAgo.of(now, status.at))
        is SaveStatus.Failed ->
            if (status.problem == SaveProblem.StorageFull) {
                stringResource(Res.string.game_save_failed_full)
            } else {
                stringResource(Res.string.game_save_failed)
            }
    }

@Composable
private fun MenuRow(
    title: String,
    hint: String?,
    onClick: () -> Unit,
    statusIsError: Boolean = false,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = AppSpacing.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = AppSpacing.sm, horizontal = AppSpacing.xs),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = AppTheme.type.bodyLg, color = AppColors.onSurface)
        if (hint != null) {
            Text(
                hint,
                style = AppTheme.type.bodySm,
                color = if (statusIsError) AppColors["error"] else AppColors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Lines(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = size.minDimension * 0.1f
        for (y in listOf(0.3f, 0.5f, 0.7f)) {
            drawLine(
                color,
                Offset(size.width * 0.15f, size.height * y),
                Offset(size.width * 0.85f, size.height * y),
                stroke,
                StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun Cross(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = size.minDimension * 0.1f
        drawLine(
            color,
            Offset(size.width * 0.25f, size.height * 0.25f),
            Offset(size.width * 0.75f, size.height * 0.75f),
            stroke,
            StrokeCap.Round,
        )
        drawLine(
            color,
            Offset(size.width * 0.75f, size.height * 0.25f),
            Offset(size.width * 0.25f, size.height * 0.75f),
            stroke,
            StrokeCap.Round,
        )
    }
}

/** Width of the panel (mock `MenuPartida`). */
private const val PANEL_WIDTH = 300
private const val SCRIM_ALPHA = 0.5f
private const val BUTTON_ALPHA = 0.9f

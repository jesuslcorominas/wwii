package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.movement.MovementRejection
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.transport.TransportEvent
import com.jesuslcorominas.mesademando.ui.board.BoardStyle
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.move_aboard
import com.jesuslcorominas.mesademando.ui.resources.move_bridge
import com.jesuslcorominas.mesademando.ui.resources.move_cancel
import com.jesuslcorominas.mesademando.ui.resources.move_carrier_row
import com.jesuslcorominas.mesademando.ui.resources.move_change_route
import com.jesuslcorominas.mesademando.ui.resources.move_confirm
import com.jesuslcorominas.mesademando.ui.resources.move_hint_disembark
import com.jesuslcorominas.mesademando.ui.resources.move_hint_embark
import com.jesuslcorominas.mesademando.ui.resources.move_hint_nothing
import com.jesuslcorominas.mesademando.ui.resources.move_hint_route
import com.jesuslcorominas.mesademando.ui.resources.move_hint_select
import com.jesuslcorominas.mesademando.ui.resources.move_hint_stack
import com.jesuslcorominas.mesademando.ui.resources.move_hint_target
import com.jesuslcorominas.mesademando.ui.resources.move_hint_zone
import com.jesuslcorominas.mesademando.ui.resources.move_remove_stop
import com.jesuslcorominas.mesademando.ui.resources.move_route_refused
import com.jesuslcorominas.mesademando.ui.resources.move_route_unreachable
import com.jesuslcorominas.mesademando.ui.resources.move_type_air
import com.jesuslcorominas.mesademando.ui.resources.move_type_land
import com.jesuslcorominas.mesademando.ui.resources.move_type_naval
import com.jesuslcorominas.mesademando.ui.resources.move_undo
import com.jesuslcorominas.mesademando.ui.resources.move_war_text
import com.jesuslcorominas.mesademando.ui.resources.move_war_title
import com.jesuslcorominas.mesademando.ui.rulebook.RuleHelpLine
import com.jesuslcorominas.mesademando.ui.rulebook.movementHelp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The controls of the movement phase, until the HUD of #22 takes them over: the selected counter, the
 * list of a stack's cargo (rows of 48 dp), a line on what the previewed move does, and Undo, Cancel and
 * Move (44 dp at least, the main action last, under the thumb).
 */
@Composable
fun MovementPanel(
    context: GameContext,
    style: BoardStyle,
    selection: Selection,
    canUndo: Boolean,
    onPickCargo: (CounterId) -> Unit,
    onPickCarrier: () -> Unit,
    onUndo: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    canEditRoute: Boolean = false,
    onEditRoute: () -> Unit = {},
    onRemoveStop: () -> Unit = {},
) {
    val picked = selection.pickedOrNull()
    val target = selection.previewOrNull()?.target
    val editing = selection as? Selection.EditRoute
    Column(
        modifier
            .background(style.floatingSurface.copy(alpha = 1f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (picked != null) {
                CounterTitle(context, style, picked.counter)
                if (picked.cargo.isNotEmpty()) {
                    Text(
                        stringResource(Res.string.move_aboard, picked.cargo.size).uppercase(),
                        color = style.floatingContent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(
                        style,
                        stringResource(Res.string.move_carrier_row),
                        picked.counter == picked.carrier,
                        onPickCarrier,
                    )
                    for (cargo in picked.cargo) {
                        Row(style, counterName(context, cargo), picked.counter == cargo) { onPickCargo(cargo) }
                    }
                }
            }
            val refusal = picked?.refusal?.takeIf { target == null }
            val routeRefusal = editing?.refusal
            when {
                refusal != null -> RuleHelpLine(movementHelp(refusal.reason), style.floatingContent)
                routeRefusal != null -> RouteRefusalLine(routeRefusal, style)
                editing != null ->
                    Text(
                        stringResource(Res.string.move_hint_route),
                        color = style.floatingContent,
                        fontSize = 14.sp,
                    )
                else -> Text(stringResource(hintOf(picked, target)), color = style.floatingContent, fontSize = 14.sp)
            }
            if (crossesBridge(selection)) {
                Text(stringResource(Res.string.move_bridge), color = style.floatingContent, fontSize = 14.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (editing != null) {
                OutlinedButton(
                    onRemoveStop,
                    Modifier.weight(1f).heightIn(min = 44.dp),
                    enabled = editing.edit.stops.isNotEmpty(),
                ) {
                    Text(stringResource(Res.string.move_remove_stop), maxLines = 1)
                }
            } else if (canEditRoute) {
                // In the place of «Undo», which waits until the preview is cancelled: the panel keeps its height.
                OutlinedButton(onEditRoute, Modifier.weight(1f).heightIn(min = 44.dp)) {
                    Text(stringResource(Res.string.move_change_route), maxLines = 1)
                }
            } else {
                OutlinedButton(onUndo, Modifier.weight(1f).heightIn(min = 44.dp), enabled = canUndo) {
                    Text(stringResource(Res.string.move_undo), maxLines = 1)
                }
            }
            if (picked != null) {
                OutlinedButton(onCancel, Modifier.weight(1f).heightIn(min = 44.dp)) {
                    Text(stringResource(Res.string.move_cancel), maxLines = 1)
                }
            }
        }
        // The main action last and full width, under the thumb (ADR 0007).
        Button(onConfirm, Modifier.fillMaxWidth().heightIn(min = 44.dp), enabled = target != null) {
            Text(stringResource(Res.string.move_confirm), maxLines = 1)
        }
    }
}

/** Whether the previewed move of [selection] crosses a strait over a bridge, as the engine's dry run says. */
internal fun crossesBridge(selection: Selection): Boolean =
    selection
        .previewOrNull()
        ?.result
        ?.events
        ?.any { it is TransportEvent.StraitCrossed } == true

/** Why the last stop tapped was not added to the route: the engine's reason, or that no route goes on. */
@Composable
private fun RouteRefusalLine(
    refusal: RouteRefusal,
    style: BoardStyle,
) {
    when (val reason = refusal.reason) {
        is MovementRejection -> RuleHelpLine(movementHelp(reason), style.floatingContent)
        null -> Text(stringResource(Res.string.move_route_unreachable), color = style.floatingContent, fontSize = 14.sp)
        else -> Text(stringResource(Res.string.move_route_refused), color = style.floatingContent, fontSize = 14.sp)
    }
}

/**
 * The dialog of an action that brings [nations] into the war, named as the catalog names them: a move by
 * default, or the action of [text] confirmed with [confirmLabel].
 */
@Composable
fun WarDialog(
    context: GameContext,
    nations: List<NationId>,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    text: StringResource = Res.string.move_war_text,
    confirmLabel: StringResource = Res.string.move_confirm,
) {
    val names = nations.joinToString(", ") { context.catalog.nation(it)?.name ?: it.value }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(Res.string.move_war_title)) },
        text = { Text(stringResource(text, names)) },
        confirmButton = { TextButton(onConfirm) { Text(stringResource(confirmLabel)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(Res.string.move_cancel)) } },
    )
}

@Composable
private fun CounterTitle(
    context: GameContext,
    style: BoardStyle,
    counter: CounterId,
) {
    val data = context.counter(counter) ?: return
    Column {
        Text(
            stringResource(typeName(data.type)),
            color = style.floatingContent,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            context.catalog.nation(data.nation)?.name ?: data.nation.value,
            color = style.floatingContent,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun Row(
    style: BoardStyle,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Text(
        label,
        color = style.floatingContent,
        fontSize = 15.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) style.selectionRing else style.floatingBorder,
                    shape,
                ).clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 14.dp),
    )
}

@Composable
internal fun counterName(
    context: GameContext,
    counter: CounterId,
): String {
    val data = context.counter(counter) ?: return counter.value
    return "${stringResource(typeName(data.type))} · ${context.catalog.nation(data.nation)?.name ?: data.nation.value}"
}

internal fun typeName(type: CounterType): StringResource =
    when (type) {
        CounterType.LAND -> Res.string.move_type_land
        CounterType.NAVAL -> Res.string.move_type_naval
        CounterType.AIR -> Res.string.move_type_air
    }

private fun hintOf(
    picked: Selection.Picked?,
    target: MoveTarget?,
): StringResource =
    when {
        picked == null -> Res.string.move_hint_select
        target?.stopsInEnemyZone == true -> Res.string.move_hint_zone
        target?.kind == TargetKind.EMBARK -> Res.string.move_hint_embark
        target?.kind == TargetKind.DISEMBARK -> Res.string.move_hint_disembark
        target != null -> Res.string.move_hint_target
        picked.cargo.isNotEmpty() && picked.counter == picked.carrier -> Res.string.move_hint_stack
        picked.options.isEmpty -> Res.string.move_hint_nothing
        else -> Res.string.move_hint_target
    }

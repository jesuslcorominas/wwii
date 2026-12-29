package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.ui.board.BoardStyle
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.move_undo
import com.jesuslcorominas.mesademando.ui.resources.place_automatic
import com.jesuslcorominas.mesademando.ui.resources.place_done
import com.jesuslcorominas.mesademando.ui.resources.place_hint
import com.jesuslcorominas.mesademando.ui.resources.place_nation_count
import com.jesuslcorominas.mesademando.ui.resources.place_title_deployment
import com.jesuslcorominas.mesademando.ui.resources.place_title_reinforcements
import com.jesuslcorominas.mesademando.ui.resources.place_type_count
import org.jetbrains.compose.resources.stringResource

/**
 * The tray of the initial deployment and the reinforcements (DESIGN: `Despliegue`, `Refuerzos`): the title of
 * the phase, the nations with counters to place (when there is more than one), the types of counter of the nation
 * shown with how many are left (rows of 48 dp, the one chosen ringed), Undo and «automatic deployment» (44 dp at
 * least), and how to place and withdraw. The help goes last, as in [CombatPanel]: in a phone it is what may be left
 * under the fold. With [wrapNations] the nations take the lines they need; without it, a single row that scrolls
 * sideways, for a panel too short for more. The phase closes with the button of the HUD, under the panel, which
 * also says how many counters are left.
 */
@Composable
fun PlacementPanel(
    context: GameContext,
    style: BoardStyle,
    view: PlacementView,
    onNation: (NationId) -> Unit,
    onType: (CounterType) -> Unit,
    onUndo: () -> Unit,
    onAutomatic: () -> Unit,
    wrapNations: Boolean,
    modifier: Modifier = Modifier,
) {
    // Everything scrolls: in a landscape phone the panel is short, and the phase button stays under it.
    Column(
        modifier
            .background(style.floatingSurface.copy(alpha = 1f))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val title =
            when (view.phase) {
                PlacementPhase.DEPLOYMENT -> Res.string.place_title_deployment
                PlacementPhase.REINFORCEMENTS -> Res.string.place_title_reinforcements
            }
        Text(
            stringResource(title),
            color = style.floatingContent,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (view.nations.size > 1) {
            val tiles: @Composable () -> Unit = {
                for (entry in view.nations) {
                    val name = context.catalog.nation(entry.nation)?.name ?: entry.nation.value
                    Tile(
                        style = style,
                        label = stringResource(Res.string.place_nation_count, name, entry.count),
                        selected = entry.nation == view.nation,
                        enabled = true,
                        onClick = { onNation(entry.nation) },
                    )
                }
            }
            val gap = Arrangement.spacedBy(8.dp)
            if (wrapNations) {
                FlowRow(horizontalArrangement = gap, verticalArrangement = gap) { tiles() }
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = gap) { tiles() }
            }
        }
        if (view.remaining > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (group in view.groups) {
                    Tile(
                        style = style,
                        label =
                            stringResource(typeName(group.type)) + "\n" +
                                stringResource(Res.string.place_type_count, group.count),
                        selected = group.type == view.type,
                        enabled = group.count > 0,
                        onClick = { onType(group.type) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        // How many are left shows under the phase button; here only that nothing is.
        if (view.remaining == 0) {
            Text(
                stringResource(Res.string.place_done),
                color = style.floatingContent,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onUndo, Modifier.weight(1f).heightIn(min = 44.dp), enabled = view.canUndo) {
                Text(stringResource(Res.string.move_undo), maxLines = 1)
            }
            if (view.canPlaceAutomatically) {
                OutlinedButton(onAutomatic, Modifier.weight(1f).heightIn(min = 44.dp)) {
                    Text(stringResource(Res.string.place_automatic), maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
        Text(stringResource(Res.string.place_hint), color = style.floatingContent, fontSize = 13.sp)
    }
}

@Composable
private fun Tile(
    style: BoardStyle,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) style.selectionRing else style.floatingBorder,
                shape,
            ).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = style.floatingContent,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
        )
    }
}

private const val DISABLED_ALPHA = 0.4f

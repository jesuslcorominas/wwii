package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sign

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
            val labels =
                view.groups.map {
                    stringResource(typeName(it.type)) + "\n" + stringResource(Res.string.place_type_count, it.count)
                }
            TypeRow(labels) {
                view.groups.forEachIndexed { index, group ->
                    Tile(
                        style = style,
                        label = labels[index],
                        selected = group.type == view.type,
                        enabled = group.count > 0,
                        onClick = { onType(group.type) },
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
            OutlinedButton(
                onUndo,
                Modifier.weight(1f).heightIn(min = 44.dp),
                enabled = view.canUndo,
                contentPadding = BUTTON_PADDING,
            ) {
                Text(stringResource(Res.string.move_undo), Modifier.insetUnlessWordsBreak(), maxLines = 1)
            }
            if (view.canPlaceAutomatically) {
                OutlinedButton(
                    onAutomatic,
                    Modifier.weight(1f).heightIn(min = 44.dp),
                    contentPadding = BUTTON_PADDING,
                ) {
                    Text(
                        stringResource(Res.string.place_automatic),
                        Modifier.insetUnlessWordsBreak(),
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Text(stringResource(Res.string.place_hint), color = style.floatingContent, fontSize = 13.sp)
    }
}

/**
 * The types of counter side by side, all of the same width. When the longest word of one does not fit in it, as with
 * a larger text in the panel beside the board, that one takes what it needs and the others share what is left. The
 * room is that of the [labels] as when chosen, in a heavier font, for the widths to stay when another is chosen.
 */
@Composable
private fun TypeRow(
    labels: List<String>,
    tiles: @Composable () -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val chosen = LocalTextStyle.current.merge(fontSize = TILE_TEXT, fontWeight = FontWeight.SemiBold)
    Layout(tiles) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val room = (constraints.maxWidth - gap * (measurables.size - 1)).coerceAtLeast(0)
        val needs =
            labels.map {
                val words =
                    measurer
                        .measure(it, chosen)
                        .multiParagraph.intrinsics.minIntrinsicWidth
                ceil(words).toInt() + TILE_PADDING.roundToPx() * 2
            }
        val widths = shareWidth(room, needs)
        val placeables = measurables.mapIndexed { i, tile -> tile.measure(Constraints.fixedWidth(widths[i])) }
        layout(constraints.maxWidth, placeables.maxOfOrNull { it.height } ?: 0) {
            var x = 0
            for (placeable in placeables) {
                placeable.placeRelative(x, 0)
                x += placeable.width + gap
            }
        }
    }
}

/**
 * [room] shared among as many as there are in [needs]: the same for all, rounded as a `Row` does, or, when that is
 * too little for some and there is enough in all, what they need for those and the same for the rest.
 */
private fun shareWidth(
    room: Int,
    needs: List<Int>,
): List<Int> {
    val each = (room.toFloat() / needs.size).roundToInt()
    val rest = room - each * needs.size
    val equal = needs.indices.map { if (it < abs(rest)) each + rest.sign else each }
    if (needs.sum() > room || needs.indices.all { needs[it] <= equal[it] }) return equal
    val widths = needs.toMutableList()
    var left = room
    // From the one that needs the most: once an equal share is enough for one, it is for all that follow.
    needs.indices.sortedByDescending { needs[it] }.forEachIndexed { done, i ->
        widths[i] = maxOf(needs[i], left / (needs.size - done))
        left -= widths[i]
    }
    return widths
}

/**
 * The room a button leaves at the sides of its text, on top of [BUTTON_PADDING]: it gives way, as much as needed,
 * when the longest word of the text would not fit. The text is centred in the button, so it only has to be narrower.
 */
private fun Modifier.insetUnlessWordsBreak(): Modifier =
    layout { text, constraints ->
        val inset = constraints.maxWidth - (BUTTON_INSET * 2).roundToPx()
        val word = text.minIntrinsicWidth(Constraints.Infinity).coerceAtMost(constraints.maxWidth)
        val placeable = text.measure(constraints.copy(minWidth = 0, maxWidth = maxOf(inset, word)))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

@Composable
private fun Tile(
    style: BoardStyle,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) style.selectionRing else style.floatingBorder,
                shape,
            ).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = TILE_PADDING, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = style.floatingContent,
            fontSize = TILE_TEXT,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
        )
    }
}

private const val DISABLED_ALPHA = 0.4f

/** The size of the text of a tile, and the room at its sides. */
private val TILE_TEXT = 14.sp
private val TILE_PADDING = 6.dp

/** The least room at the sides of the text of a button, as in the combat panel; with [BUTTON_INSET], the usual 24 dp. */
private val BUTTON_PADDING = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
private val BUTTON_INSET = 16.dp

package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.PhasedTurnSequence
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.play.HistoryFilter
import com.jesuslcorominas.mesademando.ui.board.play.HistoryLine
import com.jesuslcorominas.mesademando.ui.board.play.HistoryTopic
import com.jesuslcorominas.mesademando.ui.board.play.HistoryTurn
import com.jesuslcorominas.mesademando.ui.board.play.historyBlockText
import com.jesuslcorominas.mesademando.ui.board.play.historyLineText
import com.jesuslcorominas.mesademando.ui.components.FoldRow
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.goals_collapsed
import com.jesuslcorominas.mesademando.ui.resources.goals_expanded
import com.jesuslcorominas.mesademando.ui.resources.history_all_sides
import com.jesuslcorominas.mesademando.ui.resources.history_entries
import com.jesuslcorominas.mesademando.ui.resources.history_none
import com.jesuslcorominas.mesademando.ui.resources.history_see_all
import com.jesuslcorominas.mesademando.ui.resources.history_title
import com.jesuslcorominas.mesademando.ui.resources.history_topic_all
import com.jesuslcorominas.mesademando.ui.resources.history_topic_combats
import com.jesuslcorominas.mesademando.ui.resources.history_topic_moves
import com.jesuslcorominas.mesademando.ui.resources.history_topic_owners
import com.jesuslcorominas.mesademando.ui.resources.hud_deployment
import com.jesuslcorominas.mesademando.ui.resources.hud_log_empty
import com.jesuslcorominas.mesademando.ui.resources.hud_turn
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The history of the game (`HudPanel.History`): every line of every side, the most recent turn on top and, in each
 * turn, its phases and lines in the order they were played. The current turn and the one before are unfolded, the
 * rest folded; chips narrow it to one side or one sort of line. A lazy list: only the lines on screen are composed.
 * Tapping a line picks it ([selected]) through [onLine].
 */
@Composable
internal fun ColumnScope.HistoryPanel(
    context: GameContext,
    history: List<HistoryTurn>,
    sides: List<Side>,
    selected: HistoryLine?,
    onLine: (HistoryLine) -> Unit,
    onClose: () -> Unit,
) {
    var filter by remember { mutableStateOf(HistoryFilter()) }
    // The turns folded or unfolded by hand, against what each one starts as.
    var toggled by remember { mutableStateOf(emptySet<Int>()) }
    val shown = remember(history, filter) { filter.of(history) }
    val last = history.lastOrNull()?.turn
    val entries = remember(shown) { shown.sumOf { turn -> turn.blocks.sumOf { it.lines.size } } }

    PanelHeader(
        stringResource(Res.string.history_title),
        pluralStringResource(Res.plurals.history_entries, entries, entries),
        onClose,
    )
    val sideOptions = listOf(null to stringResource(Res.string.history_all_sides)) + sides.map { it to sideName(it) }
    val topicOptions = HistoryTopic.entries.map { it to stringResource(topicName(it)) }
    val empty =
        when {
            history.isEmpty() -> stringResource(Res.string.hud_log_empty)
            shown.isEmpty() -> stringResource(Res.string.history_none)
            else -> null
        }
    // The chips go in the list, not above it: on a phone in portrait the panel is short, and they scroll away
    // with the lines instead of leaving the list no room.
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
        item(key = "sides", contentType = "chips") {
            FilterChips(sideOptions, filter.side) { filter = filter.copy(side = it) }
        }
        item(key = "topics", contentType = "chips") {
            FilterChips(topicOptions, filter.topic) { filter = filter.copy(topic = it) }
        }
        if (empty != null) {
            item(key = "empty", contentType = "empty") { Empty(empty) }
        }
        for (turn in shown.asReversed()) {
            val opensByItself = last != null && turn.turn >= last - 1
            val expanded = opensByItself != (turn.turn in toggled)
            turn(context, turn, expanded, selected, onLine) {
                toggled = if (turn.turn in toggled) toggled - turn.turn else toggled + turn.turn
            }
        }
    }
}

/**
 * The history in the summary panel: its latest lines, the most recent first, and «see all», which opens the whole
 * history ([onSeeAll]). It takes the height left and scrolls by itself.
 */
@Composable
internal fun ColumnScope.HistoryPreview(
    context: GameContext,
    history: List<HistoryTurn>,
    onSeeAll: () -> Unit,
) {
    val latest =
        remember(history) {
            history
                .asReversed()
                .asSequence()
                .flatMap { turn ->
                    turn.blocks
                        .asReversed()
                        .asSequence()
                        .flatMap { it.lines.asReversed() }
                }.take(PREVIEW_LINES)
                .toList()
        }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { PanelLabel(stringResource(Res.string.history_title)) }
        if (history.isNotEmpty()) {
            TextButton(onSeeAll, Modifier.heightIn(min = AppSpacing.touchTarget)) {
                Text(stringResource(Res.string.history_see_all), color = AppColors.primary)
            }
        }
    }
    if (latest.isEmpty()) {
        Empty(stringResource(Res.string.hud_log_empty))
        return
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        items(latest.size, contentType = { "line" }) { index ->
            Text(historyLineText(context, latest[index]), style = AppTheme.type.bodyMd, color = AppColors.onSurface)
        }
    }
}

/** A [turn] of the history: its heading, which folds it, and, [expanded], its phases and their lines. */
private fun LazyListScope.turn(
    context: GameContext,
    turn: HistoryTurn,
    expanded: Boolean,
    selected: HistoryLine?,
    onLine: (HistoryLine) -> Unit,
    onToggle: () -> Unit,
) {
    item(key = "turn-${turn.turn}", contentType = "turn") {
        FoldRow(
            text = turnName(turn.turn),
            expanded = expanded,
            state = stringResource(if (expanded) Res.string.goals_expanded else Res.string.goals_collapsed),
            onToggle = onToggle,
            modifier = Modifier.semantics { heading() },
            style = AppTheme.type.labelMd,
            color = AppColors.onSurfaceVariant,
        )
    }
    if (!expanded) return
    turn.blocks.forEachIndexed { b, block ->
        item(key = "block-${turn.turn}-$b", contentType = "block") {
            Text(
                historyBlockText(block),
                style = AppTheme.type.labelLg,
                color = AppColors.onSurface,
                modifier = Modifier.padding(top = AppSpacing.xs).semantics { heading() },
            )
        }
        items(block.lines.size, key = { "line-${turn.turn}-$b-$it" }, contentType = { "line" }) { index ->
            val line = block.lines[index]
            LineRow(historyLineText(context, line), line == selected) { onLine(line) }
        }
    }
}

/** A line of the history, which can be tapped to see it on the map; the one [picked] stands out. */
@Composable
private fun LineRow(
    text: String,
    picked: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(AppRadii.sm)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (picked) AppColors["primary-container"] else Color.Transparent)
            .border(1.dp, if (picked) AppColors.primary else Color.Transparent, shape)
            .selectable(selected = picked, role = Role.Button, onClick = onClick)
            .heightIn(min = LINE_HEIGHT)
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = AppTheme.type.bodyMd, color = AppColors.onSurface)
    }
}

/**
 * One choice of [options], as chips in a single row that scrolls sideways when they do not fit: on a phone the
 * panel is a sheet under the map, and chips in several rows would leave the list no room.
 */
@Composable
private fun <T> FilterChips(
    options: List<Pair<T, String>>,
    chosen: T,
    onChoose: (T) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        for ((value, label) in options) {
            val on = value == chosen
            val shape = RoundedCornerShape(AppRadii.sm)
            Box(
                Modifier
                    .clip(shape)
                    .background(if (on) AppColors.primary else AppColors.surfaceContainerHigh, shape)
                    .selectable(selected = on, role = Role.RadioButton) { onChoose(value) }
                    .heightIn(min = AppSpacing.touchTarget)
                    .padding(horizontal = AppSpacing.md),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = AppTheme.type.labelLg,
                    color = if (on) AppColors.onPrimary else AppColors.onSurface,
                )
            }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant)
}

@Composable
private fun turnName(turn: Int): String =
    if (turn == PhasedTurnSequence.DEPLOYMENT_TURN) {
        stringResource(Res.string.hud_deployment)
    } else {
        stringResource(Res.string.hud_turn, turn)
    }

private fun topicName(topic: HistoryTopic): StringResource =
    when (topic) {
        HistoryTopic.ALL -> Res.string.history_topic_all
        HistoryTopic.MOVES -> Res.string.history_topic_moves
        HistoryTopic.COMBATS -> Res.string.history_topic_combats
        HistoryTopic.OWNERS -> Res.string.history_topic_owners
    }

/** How many of the latest lines the summary shows. */
private const val PREVIEW_LINES = 20

/** The least height of a line, to tap it with a finger. */
private val LINE_HEIGHT = 48.dp

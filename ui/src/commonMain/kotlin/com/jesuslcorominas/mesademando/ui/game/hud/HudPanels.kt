package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.conquest.TerritoryStatus
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.PhasedTurnSequence
import com.jesuslcorominas.mesademando.core.map.CityKind
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals
import com.jesuslcorominas.mesademando.ui.components.FoldRow
import com.jesuslcorominas.mesademando.ui.components.SidePresentation
import com.jesuslcorominas.mesademando.ui.components.SideSwatch
import com.jesuslcorominas.mesademando.ui.components.VictoryGoalsText
import com.jesuslcorominas.mesademando.ui.components.WholeWordsText
import com.jesuslcorominas.mesademando.ui.components.joinedList
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.direction_0
import com.jesuslcorominas.mesademando.ui.resources.direction_1
import com.jesuslcorominas.mesademando.ui.resources.direction_2
import com.jesuslcorominas.mesademando.ui.resources.direction_3
import com.jesuslcorominas.mesademando.ui.resources.direction_4
import com.jesuslcorominas.mesademando.ui.resources.direction_5
import com.jesuslcorominas.mesademando.ui.resources.goals_collapsed
import com.jesuslcorominas.mesademando.ui.resources.goals_expanded
import com.jesuslcorominas.mesademando.ui.resources.goals_title
import com.jesuslcorominas.mesademando.ui.resources.hex_airport
import com.jesuslcorominas.mesademando.ui.resources.hex_city
import com.jesuslcorominas.mesademando.ui.resources.hex_control
import com.jesuslcorominas.mesademando.ui.resources.hex_counter_aboard
import com.jesuslcorominas.mesademando.ui.resources.hex_counter_factors
import com.jesuslcorominas.mesademando.ui.resources.hex_counter_moved
import com.jesuslcorominas.mesademando.ui.resources.hex_counter_name
import com.jesuslcorominas.mesademando.ui.resources.hex_counters
import com.jesuslcorominas.mesademando.ui.resources.hex_mountain
import com.jesuslcorominas.mesademando.ui.resources.hex_national_capital
import com.jesuslcorominas.mesademando.ui.resources.hex_objective
import com.jesuslcorominas.mesademando.ui.resources.hex_river
import com.jesuslcorominas.mesademando.ui.resources.hex_status
import com.jesuslcorominas.mesademando.ui.resources.hex_status_conquered
import com.jesuslcorominas.mesademando.ui.resources.hex_status_free
import com.jesuslcorominas.mesademando.ui.resources.hex_status_invaded
import com.jesuslcorominas.mesademando.ui.resources.hex_strait
import com.jesuslcorominas.mesademando.ui.resources.hex_terrain_lake
import com.jesuslcorominas.mesademando.ui.resources.hex_terrain_land
import com.jesuslcorominas.mesademando.ui.resources.hex_terrain_sea
import com.jesuslcorominas.mesademando.ui.resources.hex_territory
import com.jesuslcorominas.mesademando.ui.resources.hex_territory_capital
import com.jesuslcorominas.mesademando.ui.resources.hex_territory_value
import com.jesuslcorominas.mesademando.ui.resources.hud_close
import com.jesuslcorominas.mesademando.ui.resources.hud_deployment
import com.jesuslcorominas.mesademando.ui.resources.hud_hex
import com.jesuslcorominas.mesademando.ui.resources.hud_log
import com.jesuslcorominas.mesademando.ui.resources.hud_log_empty
import com.jesuslcorominas.mesademando.ui.resources.hud_objective_cities
import com.jesuslcorominas.mesademando.ui.resources.hud_objective_cities_description
import com.jesuslcorominas.mesademando.ui.resources.hud_side_count
import com.jesuslcorominas.mesademando.ui.resources.hud_turn
import com.jesuslcorominas.mesademando.ui.resources.objectives_counters
import com.jesuslcorominas.mesademando.ui.resources.objectives_hint
import com.jesuslcorominas.mesademando.ui.resources.objectives_none
import com.jesuslcorominas.mesademando.ui.resources.objectives_title
import com.jesuslcorominas.mesademando.ui.resources.objectives_total
import com.jesuslcorominas.mesademando.ui.resources.objectives_turn_draw
import com.jesuslcorominas.mesademando.ui.resources.objectives_turn_keep
import com.jesuslcorominas.mesademando.ui.resources.objectives_turn_over
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the side panel shows when no counter is selected. */
sealed interface HudPanel {
    data object Summary : HudPanel

    data class Hex(
        val hex: HexCoord,
    ) : HudPanel

    data object Objectives : HudPanel
}

/** The panel with nothing selected: the objective cities of each side (tap → objectives) and the log. */
@Composable
internal fun ColumnScope.SummaryPanel(
    context: GameContext,
    objectives: ObjectivesSummary,
    log: List<LogTurn>,
    onObjectives: () -> Unit,
) {
    val counts =
        objectives.sides.map { stringResource(Res.string.hud_side_count, sideName(it.side), it.objectiveCities) }
    val description = stringResource(Res.string.hud_objective_cities_description, joinedList(counts))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadii.sm))
            .clickable(role = Role.Button, onClick = onObjectives)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(vertical = AppSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        PanelLabel(stringResource(Res.string.hud_objective_cities))
        ObjectivesBar(objectives)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (side in objectives.sides) {
                Text(
                    stringResource(Res.string.hud_side_count, sideName(side.side), side.objectiveCities),
                    style = AppTheme.type.bodySm,
                    color = AppColors.onSurface,
                )
            }
        }
    }
    PanelLabel(stringResource(Res.string.hud_log))
    EventLogList(context, log, Modifier.weight(1f).fillMaxWidth())
}

/** A bar split by the objective cities each side holds, over the total. */
@Composable
private fun ObjectivesBar(objectives: ObjectivesSummary) {
    val total = objectives.total.coerceAtLeast(1)
    Row(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(AppRadii.full))
            .barTrack(),
    ) {
        for (side in objectives.sides) {
            if (side.objectiveCities > 0) {
                SideFill(side.side, Modifier.weight(side.objectiveCities.toFloat() / total).fillMaxHeight())
            }
        }
        val rest = objectives.total - objectives.sides.sumOf { it.objectiveCities }
        if (rest > 0) Spacer(Modifier.weight(rest.toFloat() / total))
    }
}

/**
 * The part of an objectives bar of [side]: its fill with an `outline` edge, so a side whose color is close to
 * the track (the darkest ones) still shows where its share ends.
 */
@Composable
private fun SideFill(
    side: Side,
    modifier: Modifier,
) {
    Box(
        modifier
            .background(SidePresentation.fill(side))
            .border(1.dp, AppColors.outline, RoundedCornerShape(AppRadii.full)),
    )
}

/**
 * The empty part of the objectives bars, under every side fill: a surface lighter than the panel, so the part
 * no side holds and the bar of a side with no objectives still show the whole.
 */
internal val BAR_TRACK: Color get() = AppColors["surface-container-high"]

/** The edge of the track, where the bar ends. */
private val BAR_TRACK_EDGE: Color get() = AppColors["outline-variant"]

/** The track of an objectives bar: its surface and its edge. */
private fun Modifier.barTrack(): Modifier =
    background(BAR_TRACK).border(1.dp, BAR_TRACK_EDGE, RoundedCornerShape(AppRadii.full))

/**
 * The game log, most recent turn and line first, with the turn above its lines (the deployment by name). A
 * lazy list: only the lines on screen are composed, so it does not grow with the game. It takes the height it
 * is given ([modifier]) and scrolls by itself.
 */
@Composable
internal fun EventLogList(
    context: GameContext,
    turns: List<LogTurn>,
    modifier: Modifier = Modifier,
) {
    if (turns.isEmpty()) {
        Text(stringResource(Res.string.hud_log_empty), style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant)
        return
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        for (turn in turns) {
            item(key = "turn-${turn.turn}", contentType = "turn") {
                Text(
                    if (turn.turn == PhasedTurnSequence.DEPLOYMENT_TURN) {
                        stringResource(Res.string.hud_deployment)
                    } else {
                        stringResource(Res.string.hud_turn, turn.turn)
                    },
                    style = AppTheme.type.labelMd,
                    color = AppColors.onSurfaceVariant,
                    modifier = Modifier.padding(top = AppSpacing.sm).semantics { heading() },
                )
            }
            items(turn.entries.size, key = { "${turn.turn}-$it" }, contentType = { "entry" }) { index ->
                Text(entryText(context, turn.entries[index]), style = AppTheme.type.bodyMd, color = AppColors.onSurface)
            }
        }
    }
}

/** The «hex detail» panel (mock `DetalleHex`). */
@Composable
internal fun ColumnScope.HexDetailPanel(
    context: GameContext,
    detail: HexDetail,
    onClose: () -> Unit,
) {
    val title = detail.city?.name ?: detail.territory?.name ?: stringResource(terrainName(detail.terrain))
    PanelHeader(title, stringResource(Res.string.hud_hex, detail.hex.q, detail.hex.r), onClose)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Chip(stringResource(terrainName(detail.terrain)))
        if (detail.mountain) Chip(stringResource(Res.string.hex_mountain))
        detail.city?.let { Chip(stringResource(cityKindName(it.kind))) }
        if (detail.objective) Chip(stringResource(Res.string.hex_objective), highlighted = true)
        if (detail.airport) Chip(stringResource(Res.string.hex_airport))
        if (detail.strait) Chip(stringResource(Res.string.hex_strait))
        for (side in detail.riverSides) Chip(stringResource(Res.string.hex_river, stringResource(DIRECTIONS[side])))
    }
    detail.territory?.let { territory ->
        Fact(
            stringResource(Res.string.hex_territory),
            nationName(context, territory.nation).let { nation ->
                // The nation in brackets only when the territory has a name of its own (a colony, a region).
                val ownName = nation != territory.name
                if (ownName) stringResource(Res.string.hex_territory_value, territory.name, nation) else nation
            },
        )
        detail.territoryStatus?.let { Fact(stringResource(Res.string.hex_status), stringResource(statusName(it))) }
    }
    if (detail.cityOwner != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.hex_control),
                style = AppTheme.type.bodyMd,
                color = AppColors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            detail.cityController?.let { SideSwatch(it, size = 14.dp) }
            Text(
                nationName(context, detail.cityOwner),
                style = AppTheme.type.bodyMd,
                color = AppColors.onSurface,
                modifier = Modifier.weight(1f).padding(start = AppSpacing.sm),
            )
        }
    }
    if (detail.counters.isNotEmpty()) {
        PanelLabel(stringResource(Res.string.hex_counters, detail.counters.size))
        for (counter in detail.counters) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(AppColors.surfaceContainerHigh, RoundedCornerShape(AppRadii.lg))
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                counter.side?.let { SideSwatch(it, size = 20.dp) }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            Res.string.hex_counter_name,
                            counterTypeName(counter.type),
                            nationName(context, counter.nation),
                        ),
                        style = AppTheme.type.labelLg,
                        color = AppColors.onSurface,
                    )
                    Text(
                        listOfNotNull(
                            stringResource(Res.string.hex_counter_factors, counter.movement, counter.combat),
                            counter.aboard.takeIf { it > 0 }?.let { stringResource(Res.string.hex_counter_aboard, it) },
                        ).joinToString(" · "),
                        style = AppTheme.type.bodySm,
                        color = AppColors.onSurfaceVariant,
                    )
                }
                if (counter.moved) {
                    Text(
                        stringResource(Res.string.hex_counter_moved),
                        style = AppTheme.type.bodySm,
                        color = AppColors.warning,
                    )
                }
            }
        }
    }
}

/** The «objectives» panel (mock `Objetivos`): each side's share and its cities; a city centres the map. */
@Composable
internal fun ColumnScope.ObjectivesPanel(
    summary: ObjectivesSummary,
    context: GameContext,
    onCity: (ObjectiveCity) -> Unit,
    onClose: () -> Unit,
) {
    PanelHeader(
        stringResource(Res.string.objectives_title),
        pluralStringResource(Res.plurals.objectives_total, summary.total, summary.total),
        onClose,
    )
    val total = summary.total.coerceAtLeast(1)
    for (side in summary.sides) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            SideSwatch(side.side, size = 16.dp)
            Text(
                sideName(side.side),
                style = AppTheme.type.labelLg,
                color = AppColors.onSurface,
                // It grows with the text, so that no name is cut in the middle of a word.
                modifier = Modifier.width(with(LocalDensity.current) { 110.sp.toDp() }),
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(AppRadii.full))
                    .barTrack(),
            ) {
                if (side.objectiveCities > 0) {
                    SideFill(side.side, Modifier.fillMaxWidth(side.objectiveCities.toFloat() / total).fillMaxHeight())
                }
            }
            Text(side.objectiveCities.toString(), style = AppTheme.type.titleMd, color = AppColors.onSurface)
        }
    }
    HowToWin(summary.goals, context)
    Text(
        stringResource(
            when {
                summary.afterLastTurn == AfterLastTurn.DRAW -> Res.string.objectives_turn_draw
                summary.turn > summary.lastTurn -> Res.string.objectives_turn_over
                else -> Res.string.objectives_turn_keep
            },
            summary.turn,
            summary.lastTurn,
        ),
        style = AppTheme.type.bodyMd,
        color = AppColors.onSurface,
        modifier =
            Modifier
                .fillMaxWidth()
                .background(AppColors.surfaceContainerHigh, RoundedCornerShape(AppRadii.lg))
                .padding(AppSpacing.md),
    )
    Text(stringResource(Res.string.objectives_hint), style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
    for (side in summary.sides) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            SideSwatch(side.side, size = 12.dp)
            PanelLabel(sideName(side.side))
            Text(
                pluralStringResource(Res.plurals.objectives_counters, side.countersInPlay, side.countersInPlay),
                style = AppTheme.type.bodySm,
                color = AppColors.onSurfaceVariant,
            )
        }
        if (side.cities.isEmpty()) {
            Text(
                stringResource(Res.string.objectives_none),
                style = AppTheme.type.bodyMd,
                color = AppColors.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                for (city in side.cities) Chip(city.city.name, onClick = { onCity(city) })
            }
        }
    }
}

/** «How to win», folded until asked for so that it does not push the cities away. */
@Composable
private fun HowToWin(
    goals: VictoryGoals,
    context: GameContext,
) {
    var expanded by remember { mutableStateOf(false) }
    FoldRow(
        text = stringResource(Res.string.goals_title),
        expanded = expanded,
        state = stringResource(if (expanded) Res.string.goals_expanded else Res.string.goals_collapsed),
        onToggle = { expanded = !expanded },
    )
    if (expanded) VictoryGoalsText(goals, context.map, context.catalog)
}

@Composable
private fun PanelHeader(
    title: String,
    subtitle: String,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            WholeWordsText(
                title,
                style = AppTheme.type.headlineMd,
                color = AppColors.onSurface,
                modifier = Modifier.semantics(mergeDescendants = true) { heading() },
            )
            Text(subtitle, style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant)
        }
        TextButton(onClose, Modifier.heightIn(min = AppSpacing.touchTarget)) {
            Text(stringResource(Res.string.hud_close), color = AppColors.primary)
        }
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(
        text.uppercase(),
        style = AppTheme.type.labelSm,
        color = AppColors.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun Fact(
    label: String,
    value: String,
) {
    Row {
        Text(label, style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = AppTheme.type.bodyMd, color = AppColors.onSurface, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Chip(
    text: String,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(AppRadii.sm)
    Text(
        text,
        style = AppTheme.type.labelLg,
        color = if (highlighted) AppColors.warning else AppColors.onSurface,
        modifier =
            Modifier
                .clip(shape)
                .background(AppColors.surfaceContainerHigh, shape)
                .then(
                    if (onClick != null) {
                        Modifier.heightIn(min = AppSpacing.touchTarget).clickable(role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    },
                ).padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
    )
}

private val DIRECTIONS =
    listOf(
        Res.string.direction_0,
        Res.string.direction_1,
        Res.string.direction_2,
        Res.string.direction_3,
        Res.string.direction_4,
        Res.string.direction_5,
    )

private fun terrainName(terrain: Terrain): StringResource =
    when (terrain) {
        Terrain.LAND -> Res.string.hex_terrain_land
        Terrain.SEA -> Res.string.hex_terrain_sea
        Terrain.LAKE -> Res.string.hex_terrain_lake
    }

private fun cityKindName(kind: CityKind): StringResource =
    when (kind) {
        CityKind.CITY -> Res.string.hex_city
        CityKind.TERRITORY_CAPITAL -> Res.string.hex_territory_capital
        CityKind.NATIONAL_CAPITAL -> Res.string.hex_national_capital
    }

private fun statusName(status: TerritoryStatus): StringResource =
    when (status) {
        TerritoryStatus.FREE -> Res.string.hex_status_free
        TerritoryStatus.INVADED -> Res.string.hex_status_invaded
        TerritoryStatus.CONQUERED -> Res.string.hex_status_conquered
    }

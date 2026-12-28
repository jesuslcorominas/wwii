package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.goals_annihilation
import com.jesuslcorominas.mesademando.ui.resources.goals_cities_hide
import com.jesuslcorominas.mesademando.ui.resources.goals_cities_show
import com.jesuslcorominas.mesademando.ui.resources.goals_draw
import com.jesuslcorominas.mesademando.ui.resources.goals_draw_each
import com.jesuslcorominas.mesademando.ui.resources.goals_draw_turn
import com.jesuslcorominas.mesademando.ui.resources.goals_end
import com.jesuslcorominas.mesademando.ui.resources.goals_end_any
import com.jesuslcorominas.mesademando.ui.resources.goals_end_each
import com.jesuslcorominas.mesademando.ui.resources.goals_end_sides
import com.jesuslcorominas.mesademando.ui.resources.goals_from
import com.jesuslcorominas.mesademando.ui.resources.goals_from_each
import com.jesuslcorominas.mesademando.ui.resources.goals_immediate
import com.jesuslcorominas.mesademando.ui.resources.goals_keep
import com.jesuslcorominas.mesademando.ui.resources.goals_keep_each
import com.jesuslcorominas.mesademando.ui.resources.goals_keep_turn
import com.jesuslcorominas.mesademando.ui.resources.goals_key_cities
import com.jesuslcorominas.mesademando.ui.resources.goals_ratio
import com.jesuslcorominas.mesademando.ui.resources.goals_surrender
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** «How to win», worked out from the goals of a game: the same for the new game screen and the objectives panel. */
internal data class VictoryGoalsPhrases(
    /** What wins at the end of any turn. */
    val immediate: List<Phrase>,
    /** What counts when the last turn ends; null when no goal waits for it. */
    val end: End?,
    /** What happens without a winner, and when there is a draw. */
    val withoutWinner: Phrase,
) {
    data class End(
        val title: Phrase,
        val lists: List<CityList>,
    )

    /** The [goals] that count the same [cities]. */
    data class CityList(
        val goals: List<Phrase>,
        /** By name, as the map names them. */
        val cities: List<String>,
    )

    companion object {
        fun of(
            goals: VictoryGoals,
            map: HexMap,
            catalog: NationCatalog,
        ): VictoryGoalsPhrases {
            fun names(cities: List<CityId>) = cities.map(map::cityName)
            val keepPlaying = goals.afterLastTurn == AfterLastTurn.KEEP_PLAYING
            val turn = listOf(goals.lastTurn)
            // Each coalition with a goal of its own, or the same goals for all.
            val each =
                goals.endGoals
                    .flatMap { it.coalitions.orEmpty() }
                    .distinct()
                    .size > 1
            val title =
                when {
                    keepPlaying && each -> Res.string.goals_from_each
                    keepPlaying -> Res.string.goals_from
                    each -> Res.string.goals_end_each
                    else -> Res.string.goals_end
                }
            val lists =
                goals.endGoals.groupBy { it.cities.toSet() }.values.map { sameCities ->
                    CityList(
                        goals = sameCities.flatMap(::endGoal),
                        cities = names(sameCities.first().cities).sortedBy(::sortKey),
                    )
                }
            return VictoryGoalsPhrases(
                immediate =
                    goals.surrenders.map { goal ->
                        Phrase(
                            Res.string.goals_surrender,
                            of = goal.coalition,
                            names = goal.nations.map { catalog.nation(it)?.name ?: it.value },
                        )
                    } +
                        listOf(
                            Phrase(Res.string.goals_annihilation),
                            Phrase(Res.string.goals_ratio, numbers = listOf(goals.forceRatio)),
                        ) + goals.keyCities.map { Phrase(Res.string.goals_key_cities, names = names(it)) },
                end = if (lists.isEmpty()) null else End(Phrase(title, numbers = turn), lists),
                withoutWinner =
                    when {
                        lists.isEmpty() && keepPlaying -> Phrase(Res.string.goals_keep_turn, numbers = turn)
                        lists.isEmpty() -> Phrase(Res.string.goals_draw_turn, numbers = turn)
                        keepPlaying && each -> Phrase(Res.string.goals_keep_each)
                        keepPlaying -> Phrase(Res.string.goals_keep)
                        each -> Phrase(Res.string.goals_draw_each)
                        else -> Phrase(Res.string.goals_draw)
                    },
            )
        }

        private fun endGoal(goal: VictoryGoals.EndGoal): List<Phrase> {
            val numbers = listOf(goal.minimum, goal.cities.size)
            return goal.coalitions?.map { Phrase(Res.string.goals_end_sides, sides = it, numbers = numbers) }
                ?: listOf(Phrase(Res.string.goals_end_any, numbers = numbers))
        }
    }
}

/** The body of «How to win», without its title: each screen puts its own above. */
@Composable
internal fun VictoryGoalsText(
    goals: VictoryGoals,
    map: HexMap,
    catalog: NationCatalog,
    modifier: Modifier = Modifier,
) {
    val phrases = remember(goals, map, catalog) { VictoryGoalsPhrases.of(goals, map, catalog) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Heading(stringResource(Res.string.goals_immediate))
        phrases.immediate.forEach { Line(it) }
        phrases.end?.let { end ->
            Heading(phraseText(end.title), Modifier.padding(top = AppSpacing.sm))
            end.lists.forEach { list ->
                list.goals.forEach { Line(it) }
                Cities(list.cities)
            }
        }
        Text(
            phraseText(phrases.withoutWinner),
            style = AppTheme.type.bodyMd,
            color = AppColors.onSurface,
            modifier = Modifier.padding(top = AppSpacing.sm),
        )
    }
}

@Composable
private fun Heading(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = AppTheme.type.labelLg,
        color = AppColors.onSurface,
        modifier = modifier.semantics { heading() },
    )
}

/** A sentence with a bullet, or with the swatches of the sides it is about. */
@Composable
private fun Line(phrase: Phrase) {
    MarkAndText(
        mark = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                if (phrase.sides.isEmpty()) {
                    Text("•", style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant)
                } else {
                    phrase.sides.forEach { SideSwatch(it) }
                }
            }
        },
        text = { Text(phraseText(phrase), style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant) },
    )
}

/** A [text] after its [mark], or below it when its longest word does not fit beside, so no word is broken. */
@Composable
private fun MarkAndText(
    mark: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    Layout(listOf(mark, text)) { (marks, texts), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val markPlaceable = marks.single().measure(loose)
        val start = markPlaceable.width + AppSpacing.sm.roundToPx()
        val left = constraints.maxWidth - start
        val beside = texts.single().minIntrinsicWidth(Constraints.Infinity) <= left
        val textPlaceable = texts.single().measure(if (beside) loose.copy(maxWidth = left) else loose)
        val x = if (beside) start else 0
        val y = if (beside) 0 else markPlaceable.height + AppSpacing.xs.roundToPx()
        layout(constraints.maxWidth, maxOf(markPlaceable.height, y + textPlaceable.height)) {
            markPlaceable.placeRelative(0, 0)
            textPlaceable.placeRelative(x, y)
        }
    }
}

/** The names of the cities a goal counts, folded until asked for. */
@Composable
private fun Cities(names: List<String>) {
    var expanded by remember(names) { mutableStateOf(false) }
    FoldRow(
        text = stringResource(if (expanded) Res.string.goals_cities_hide else Res.string.goals_cities_show),
        expanded = expanded,
        state = null,
        onToggle = { expanded = !expanded },
    )
    if (expanded) {
        Text(joinedList(names), style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant)
    }
}

/** A row that unfolds what comes below it; [state] tells a screen reader how it is when [text] does not. */
@Composable
internal fun FoldRow(
    text: String,
    expanded: Boolean,
    state: String?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = AppTheme.type.labelLg,
    color: Color = AppColors.onSurface,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadii.md))
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { if (state != null) stateDescription = state }
            .heightIn(min = AppSpacing.touchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = style, color = color, modifier = Modifier.weight(1f))
        Chevron(if (expanded) ChevronDirection.UP else ChevronDirection.DOWN)
    }
}

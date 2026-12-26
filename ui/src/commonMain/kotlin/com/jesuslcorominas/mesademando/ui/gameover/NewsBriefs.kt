package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.components.Phrase
import com.jesuslcorominas.mesademando.ui.components.PhraseText
import com.jesuslcorominas.mesademando.ui.components.cityName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.brief_held
import com.jesuslcorominas.mesademando.ui.resources.brief_held_too
import com.jesuslcorominas.mesademando.ui.resources.brief_lost
import com.jesuslcorominas.mesademando.ui.resources.brief_taken

/**
 * The short news under the story: the cities that fell in the last turn, as taken or as lost by whoever reads, and
 * the objective ones that did not fall. In a draw, what each coalition kept. Without cities there is no sentence.
 *
 * The cities of [told], which the story already speaks of, are left out: one that fell and was taken back in the
 * last turn would say the opposite of a story in which it holds.
 */
internal fun newsBriefs(
    summary: GameOverSummary,
    context: GameContext,
    state: GameState,
    told: Set<CityId> = emptySet(),
): List<Phrase> {
    val fallen =
        (summary.takenLastTurn - told).takeIf { it.isNotEmpty() }?.let { taken ->
            val cities = named(taken, context)
            val text = if (summary.youWon == false) Res.plurals.brief_lost else Res.plurals.brief_taken
            Phrase(PhraseText.Counted(text, cities.size), names = cities.map(context.map::cityName))
        }
    val rivals = Victory.coalitions(context).filter { sides -> sides.none { it in summary.winners } }
    // In a draw there are two of these, and the second is told in other words.
    val kept =
        rivals.mapNotNull { held(it, context, state, told) }.mapIndexed { index, (cities, sides) ->
            val text = if (index == 0) Res.plurals.brief_held else Res.plurals.brief_held_too
            Phrase(PhraseText.Counted(text, cities.size), of = sides, names = cities.map(context.map::cityName))
        }
    return (listOfNotNull(fallen) + kept).take(MAX_BRIEFS)
}

/** Some objective cities [coalition] holds, and the sides of it that hold them. */
private fun held(
    coalition: List<Side>,
    context: GameContext,
    state: GameState,
    told: Set<CityId>,
): Pair<List<CityId>, List<Side>>? {
    val kept = Victory.objectiveCities(context, state).filter { it !in told && state.controllerOf(it) in coalition }
    if (kept.isEmpty()) return null
    val cities = named(kept, context)
    return cities to coalition.filter { side -> cities.any { state.controllerOf(it) == side } }
}

/** The first of [cities], as many as a narrow column takes: three with short names, or two. */
private fun named(
    cities: List<CityId>,
    context: GameContext,
): List<CityId> {
    val three = cities.take(MAX_CITIES)
    return if (three.sumOf { context.map.cityName(it).length } <= MAX_LETTERS) three else cities.take(MAX_CITIES - 1)
}

private const val MAX_BRIEFS = 2
private const val MAX_CITIES = 3
private const val MAX_LETTERS = 22

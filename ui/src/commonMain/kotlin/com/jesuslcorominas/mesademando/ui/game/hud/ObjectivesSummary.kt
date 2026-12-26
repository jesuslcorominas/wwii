package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals
import com.jesuslcorominas.mesademando.ui.components.sortKey

/** An objective city and where it is, so the panel can centre the map on it. */
data class ObjectiveCity(
    val city: City,
    val hex: HexCoord,
)

/** How a side stands in objective cities and counters, with the objective cities it holds. */
data class SideObjectives(
    val side: Side,
    val objectiveCities: Int,
    val countersInPlay: Int,
    /** By name, as the map names them. */
    val cities: List<ObjectiveCity>,
)

/**
 * What the «objectives» panel and the summary bar show: the objective cities of the game and how many of
 * them, and of its counters, each side holds. The numbers are the ones of `Victory.breakdown`, the same that
 * decide the game.
 */
data class ObjectivesSummary(
    val total: Int,
    /** Every side of the game, in the order of the catalog. */
    val sides: List<SideObjectives>,
    val turn: Int,
    val lastTurn: Int,
    /** What happens when the last turn ends without a winner. */
    val afterLastTurn: AfterLastTurn,
    /** What it takes to win. */
    val goals: VictoryGoals,
) {
    companion object {
        fun of(
            context: GameContext,
            state: GameState,
            sides: List<Side>,
        ): ObjectivesSummary {
            val objectives = Victory.objectiveCities(context, state)
            val cities =
                objectives
                    .mapNotNull { id ->
                        val hex = context.map.cityHex(id) ?: return@mapNotNull null
                        val city = context.map.hex(hex)?.city ?: return@mapNotNull null
                        ObjectiveCity(city, hex)
                    }.sortedBy { sortKey(it.city.name) }
            return ObjectivesSummary(
                total = objectives.size,
                sides =
                    Victory.breakdown(context, state, sides).map { share ->
                        SideObjectives(
                            side = share.side,
                            objectiveCities = share.objectiveCities,
                            countersInPlay = share.countersInPlay,
                            cities = cities.filter { state.controllerOf(it.city.id) == share.side },
                        )
                    },
                turn = state.turn,
                lastTurn = context.setup.lastTurn,
                afterLastTurn = state.rules.victory.afterLastTurn,
                goals = VictoryGoals.of(context),
            )
        }
    }
}

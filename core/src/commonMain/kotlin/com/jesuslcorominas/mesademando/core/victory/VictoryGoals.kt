package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition

/**
 * What it takes to win a game, as data for the interface to put into words: the same conditions [Victory]
 * judges, read from the same places. Annihilation is not here because it has no figures and applies to every
 * game.
 */
data class VictoryGoals(
    /** What makes each coalition surrender, which gives the victory to the other; none for one that never does. */
    val surrenders: List<SurrenderGoal>,
    /** Times the counters in play of the enemy that give the victory at the end of any turn. */
    val forceRatio: Int,
    /** Lists of cities that give the victory at the end of any turn to the coalition holding a whole one. */
    val keyCities: List<List<CityId>>,
    /** Goals that count from the end of [lastTurn] on. */
    val endGoals: List<EndGoal>,
    val lastTurn: Int,
    /** What happens when [lastTurn] ends without a winner. */
    val afterLastTurn: AfterLastTurn,
) {
    /** Holding at least [minimum] of [cities]. */
    data class EndGoal(
        /** The coalitions of the game that can meet it, or null when it is open to any of them. */
        val coalitions: List<List<Side>>?,
        val minimum: Int,
        val cities: List<CityId>,
    )

    companion object {
        /** The goals of the game of [context]; a goal no coalition of the game can meet is left out. */
        fun of(context: GameContext): VictoryGoals {
            val coalitions = Victory.coalitions(context)
            val victory = context.ruleset.config.victory
            return VictoryGoals(
                surrenders = Victory.surrenderGoals(context.fullMap, context.catalog, context.setup),
                forceRatio = victory.forceRatio,
                keyCities = context.cityVictory.filterIsInstance<CityVictoryCondition.HoldAll>().map { it.cities },
                endGoals =
                    context.cityVictory
                        .filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()
                        .map { goal ->
                            EndGoal(
                                coalitions = if (goal.sides == null) null else coalitions.filter(goal::appliesTo),
                                minimum = goal.minimum,
                                cities = goal.cities,
                            )
                        }.filter { it.coalitions == null || it.coalitions.isNotEmpty() },
                lastTurn = context.setup.lastTurn,
                afterLastTurn = victory.afterLastTurn,
            )
        }
    }
}

/** [coalition] surrenders when every territory on the map of all of [nations] is conquered. */
data class SurrenderGoal(
    val coalition: List<Side>,
    /** In the order of the catalog; never empty. */
    val nations: List<NationId>,
)

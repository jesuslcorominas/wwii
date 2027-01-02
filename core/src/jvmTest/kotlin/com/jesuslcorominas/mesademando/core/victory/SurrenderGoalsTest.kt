package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the game says makes a coalition surrender is what the engine judges, in every game the app offers. */
class SurrenderGoalsTest {
    private val contexts: List<GameContext> =
        Europe1939AiWorld.setups.flatMap { setup ->
            listOf(Europe1939Rulesets.classic, Europe1939Rulesets.advanced).map {
                Europe1939AiWorld.context(setup, it)
            }
        }

    /** [state] with every city on the map of the territories of [nations] (of all when null) held by [holder]. */
    private fun GameContext.conquered(
        state: GameState,
        holder: NationId,
        nations: Collection<NationId>? = null,
    ): GameState {
        val cities =
            map.hexes
                .filter { hex -> nations == null || map.territoryAt(hex.coord)?.nation in nations }
                .mapNotNull { it.city?.id }
        return state.copy(cityOwners = state.cityOwners + cities.associateWith { holder })
    }

    private fun GameContext.rivalOf(
        state: GameState,
        coalition: List<Side>,
    ): NationId =
        catalog.nations
            .map { it.id }
            .first { id -> setup.isActive(id) && playingSides.any { it !in coalition && it == state.sideOf(id) } }

    @Test
    fun aCoalitionHasAGoalOnlyIfTheEngineCanMakeItSurrender() {
        for (context in contexts) {
            val goals = VictoryGoals.of(context).surrenders
            val state = GameEngine(context).start(seed = 1)
            for (coalition in Victory.coalitions(context)) {
                val all = context.conquered(state, context.rivalOf(state, coalition))
                assertEquals(
                    Victory.hasSurrendered(context, all, coalition),
                    goals.any { it.coalition == coalition },
                    "${context.setup.id} $coalition",
                )
            }
        }
    }

    @Test
    fun conqueringTheNationsOfTheGoalIsEnoughAndNoneIsLeftOver() {
        for (context in contexts) {
            val state = GameEngine(context).start(seed = 1)
            for (goal in VictoryGoals.of(context).surrenders) {
                val rival = context.rivalOf(state, goal.coalition)
                val where = "${context.setup.id} ${goal.coalition}"
                val met = context.conquered(state, rival, goal.nations)
                assertTrue(Victory.hasSurrendered(context, met, goal.coalition), where)
                for (missing in goal.nations) {
                    val short = context.conquered(state, rival, goal.nations - missing)
                    assertFalse(Victory.hasSurrendered(context, short, goal.coalition), "$where without $missing")
                }
            }
        }
    }
}

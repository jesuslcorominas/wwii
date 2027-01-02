package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.cleared
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.placed
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.reserveOf
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.CityKind
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementEvent
import com.jesuslcorominas.mesademando.core.reinforcement.Reinforcements
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The deployment and the reinforcements of the AI on the real data, with both presets. */
class AiPlacementTest {
    @Test
    fun `every side deploys every counter it can`() {
        for (preset in Europe1939Rulesets.all) {
            val context = Europe1939AiWorld.context(preset)
            var state = GameEngine(context).start(SEED)
            while (state.turn == 0) {
                val side = state.activeSide
                val phase = HeuristicAi().playPhase(context, state)
                assertTrue(phase.events.none { it is ReinforcementEvent.ReinforcementsLost }, "${preset.id} $side")
                state = phase.state
                val pending =
                    state.counters.filter { (id, location) ->
                        location is CounterLocation.PendingDeployment &&
                            state.sideOf(context.counter(id)!!.nation) == side
                    }
                assertEquals(emptyMap(), pending, "${preset.id} $side")
            }
        }
    }

    @Test
    fun `a threatened own city gets a reinforcement before the rear`() {
        for (preset in Europe1939Rulesets.all) {
            val context = Europe1939AiWorld.context(preset)
            val state = axisReinforcementsWithLand(context)
            val capital =
                context.map
                    .territoriesOf(NationId("DEU"))
                    .flatMap { context.map.hexesOf(it.id) }
                    .first {
                        context.map
                            .hex(it)
                            ?.city
                            ?.kind == CityKind.NATIONAL_CAPITAL
                    }
            var scene = state.cleared(capital, CLEAR_RADIUS)
            val enemies = scene.reserveOf("POL") + scene.reserveOf("FRA")
            val spots =
                capital
                    .ring(2)
                    .filter { context.map.hex(it)?.isLand == true && scene.countersAt(it).isEmpty() }
                    .sorted()
            for ((counter, hex) in enemies.zip(spots).take(ENEMIES)) scene = scene.placed(counter, hex)

            val profile = AiProfiles.NORMAL.copy(advanceWeight = 0.0, defenseWeight = 3.0)
            val phase = HeuristicAi(profile).playPhase(context, scene)
            val firstLand =
                phase.actions
                    .filterIsInstance<GameAction.PlaceCounter>()
                    .first { context.counter(it.counter)?.type == CounterType.LAND }
            assertEquals(capital, firstLand.hex, preset.id)
        }
    }

    /** The first Axis reinforcement phase, in a game played by the AI, with a land counter to place. */
    private fun axisReinforcementsWithLand(context: com.jesuslcorominas.mesademando.core.game.GameContext): GameState {
        val player = HeuristicAi()
        var state = GameEngine(context).start(SEED)
        while (true) {
            val due =
                state.phase == StandardRuleset.REINFORCEMENTS &&
                    state.activeSide == Side.AXIS &&
                    Reinforcements.available(context, state).any { context.counter(it)?.type == CounterType.LAND }
            if (due) return state
            state = player.playPhase(context, state).state
            check(!state.isOver) { "No Axis land reinforcement in the game" }
        }
    }

    private companion object {
        const val SEED = 1939L
        const val CLEAR_RADIUS = 3
        const val ENEMIES = 3
    }
}

package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementEvent
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The AI keeps the nations out of the war at home: in the first turns of real games, while a nation has not
 * entered the war, none of its counters stands on land outside its own territories, and none of its
 * reinforcements is lost for want of a place.
 */
class OutOfWarAiGameTest {
    @Test
    fun `the AI never takes a nation out of the war abroad nor loses its reinforcements`() {
        var checked = 0
        for (preset in Europe1939Rulesets.all) {
            val context = Europe1939AiWorld.context(preset)
            for (seed in SEEDS) {
                val played = Europe1939AiWorld.play(context, seed, HeuristicAi(AiProfiles.NORMAL), maxTurns = TURNS)
                val engine = GameEngine(context)
                var state = played.start
                for (action in played.actions) {
                    val result = assertIs<ActionResult.Applied>(engine.apply(state, action), "${preset.id}/$seed")
                    val lost =
                        result.events
                            .filterIsInstance<ReinforcementEvent.ReinforcementsLost>()
                            .flatMap { it.counters }
                            .filter { !state.isAtWar(context.counter(it)!!.nation) }
                    assertEquals(emptyList(), lost, "${preset.id}/$seed: lost out of the war after $action")
                    state = result.state
                    val abroad = abroad(context, state)
                    assertEquals(emptyList(), abroad, "${preset.id}/$seed: out of the war abroad after $action")
                    checked++
                }
            }
        }
        assertTrue(checked > 0)
    }

    /** Counters of nations out of the war on a land hex of a territory that is not of their nation. */
    private fun abroad(
        context: GameContext,
        state: GameState,
    ) = state.counters.mapNotNull { (id, location) ->
        val hex = (location as? CounterLocation.OnMap)?.hex ?: return@mapNotNull null
        val nation = context.counter(id)?.nation ?: return@mapNotNull null
        if (state.isAtWar(nation) || context.map.hex(hex)?.terrain != Terrain.LAND) return@mapNotNull null
        val owner = context.map.territoryAt(hex)?.nation
        id.takeIf { owner != nation }
    }

    private companion object {
        val SEEDS = listOf(1L, 2L, 3L)

        /** Past the last scheduled entry of the USSR in both rulesets. */
        const val TURNS = 6
    }
}

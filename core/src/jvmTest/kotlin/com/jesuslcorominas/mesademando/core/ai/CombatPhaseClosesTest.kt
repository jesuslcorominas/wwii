package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The combat phase always closes: games of the AI against itself with the advanced rules, whose zones of control
 * oblige to attack every target, with several seeds. `play` fails when a turn of the AI does not move the game on.
 */
class CombatPhaseClosesTest {
    @Test
    fun `games of the test scenario never get stuck in a combat phase`() {
        val context = Europe1939AiWorld.scenarioContext(Europe1939Rulesets.advanced)
        for (seed in SEEDS) {
            val played = Europe1939AiWorld.play(context, seed, HeuristicAi())
            assertTrue(played.end.isOver, "seed $seed")
        }
    }

    @Test
    fun `the first turns of the campaign never get stuck in a combat phase`() {
        val context = Europe1939AiWorld.context(Europe1939Rulesets.advanced)
        for (seed in SEEDS.take(CAMPAIGN_SEEDS)) {
            val played = Europe1939AiWorld.play(context, seed, HeuristicAi(), maxTurns = CAMPAIGN_TURNS)
            assertTrue(played.end.isOver || played.end.turn > CAMPAIGN_TURNS, "seed $seed")
        }
    }

    private companion object {
        val SEEDS = (1L..12L).toList()
        const val CAMPAIGN_SEEDS = 3
        const val CAMPAIGN_TURNS = 4
    }
}

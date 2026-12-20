package com.jesuslcorominas.wwii.core.ai

import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.EngineEvent
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.ReplayResult
import com.jesuslcorominas.wwii.core.game.SavedGame
import com.jesuslcorominas.wwii.core.game.json.GameJson
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.wwii.core.ruleset.RulesPreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The test scenario of the data played whole by the AI against itself with both rulesets: it starts in its first
 * turn, ends by its last one, stays in its area, is played only by the sides of its nations and replays to the same
 * state.
 */
class ScenarioAiGameTest {
    private val seed = 1940L

    @Test
    fun `a classic game of the scenario played by the AI reaches its end and replays`() {
        checkGame(Europe1939Rulesets.classic)
    }

    @Test
    fun `an advanced game of the scenario played by the AI reaches its end and replays`() {
        checkGame(Europe1939Rulesets.advanced)
    }

    @Test
    fun `the campaign is still played on the whole map`() {
        val context = Europe1939AiWorld.context(Europe1939Rulesets.classic)

        assertSame(context.fullMap, context.map)
        assertSame(context.ruleset.turnSequence, context.turnSequence)
    }

    private fun checkGame(preset: RulesPreset) {
        val context = Europe1939AiWorld.scenarioContext(preset)
        val setup = context.setup
        val played = Europe1939AiWorld.play(context, seed, HeuristicAi())
        val end = played.end
        println("${setup.id}/${preset.id}: ${end.result} in turn ${end.turn}, ${played.actions.size} actions")

        assertNotNull(end.result, "The game did not end")
        val turns = played.events.filterIsInstance<EngineEvent.TurnStarted>()
        assertEquals((setup.firstTurn..setup.lastTurn).toList(), turns.map { it.turn }.distinct().take(setup.turnCount))
        assertTrue(turns.all { it.turn in setup.firstTurn..setup.lastTurn }, "$turns")
        assertTrue(end.turn <= setup.lastTurn)

        val playing = setOf(Side.AXIS, Side.WESTERN_ALLIES)
        assertTrue(turns.all { playing.containsAll(it.order) }, "$turns")
        assertTrue(played.start.turnOrder.toSet() == playing)

        // The AI acted: something moved on the board after the deployment.
        assertTrue(played.actionTurns.any { it >= setup.firstTurn })

        val outside =
            end.counters.values
                .mapNotNull { (it as? CounterLocation.OnMap)?.hex }
                .filter { it !in context.map }
        assertEquals(emptyList(), outside)

        val saved = SavedGame(played.start, played.actions)
        val replayed =
            assertIs<ReplayResult.Completed>(
                GameEngine(context).replay(GameJson.decodeSavedGame(GameJson.encodeSavedGame(saved))),
            )
        assertEquals(GameJson.encodeState(end), GameJson.encodeState(replayed.state))
    }
}

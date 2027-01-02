package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The test scenario and every scenario of the data played whole by the AI against itself with both rulesets: each
 * starts in its first turn, ends by its last one with a result, stays in its area, is played only by the sides of
 * its nations and replays to the same state.
 */
class ScenarioAiGameTest {
    private val seed = 1940L

    @Test
    fun `a classic game of the scenario played by the AI reaches its end and replays`() {
        checkGame(Europe1939AiWorld.scenarioContext(Europe1939Rulesets.classic))
    }

    @Test
    fun `an advanced game of the scenario played by the AI reaches its end and replays`() {
        checkGame(Europe1939AiWorld.scenarioContext(Europe1939Rulesets.advanced))
    }

    @Test
    fun `every scenario of the data is played to its end with both rulesets and replays`() {
        for (setup in Europe1939AiWorld.scenarios) {
            for (preset in Europe1939Rulesets.all) checkGame(Europe1939AiWorld.context(setup, preset))
        }
    }

    @Test
    fun `the campaign is still played on the whole map`() {
        val context = Europe1939AiWorld.context(Europe1939Rulesets.classic)

        assertSame(context.fullMap, context.map)
        assertSame(context.ruleset.turnSequence, context.turnSequence)
    }

    private fun checkGame(context: GameContext) {
        val setup = context.setup
        val preset = Europe1939Rulesets.all.first { it.config == context.ruleset.config }
        val played = Europe1939AiWorld.play(context, seed, HeuristicAi())
        val end = played.end
        println("${setup.id}/${preset.id}: ${end.result} in turn ${end.turn}, ${played.actions.size} actions")

        val label = "${setup.id}/${preset.id}"
        assertNotNull(end.result, "$label: the game did not end")
        val turns = played.events.filterIsInstance<EngineEvent.TurnStarted>()
        // Every turn from the first one to the one it ended in, and none outside the scenario.
        assertEquals((setup.firstTurn..end.turn).toList(), turns.map { it.turn }.distinct(), label)
        assertTrue(end.turn <= setup.lastTurn, label)

        val playing = assertNotNull(setup.playingSides(context.catalog), label)
        assertTrue(turns.all { playing.containsAll(it.order) }, "$label: $turns")
        assertEquals(playing, played.start.turnOrder.toSet(), label)

        // The AI acted: something moved on the board after the deployment.
        assertTrue(played.actionTurns.any { it >= setup.firstTurn }, label)

        val outside =
            end.counters.values
                .mapNotNull { (it as? CounterLocation.OnMap)?.hex }
                .filter { it !in context.map }
        assertEquals(emptyList(), outside, label)

        val saved = SavedGame(played.start, played.actions)
        val replayed =
            assertIs<ReplayResult.Completed>(
                GameEngine(context).replay(GameJson.decodeSavedGame(GameJson.encodeSavedGame(saved))),
            )
        assertEquals(GameJson.encodeState(end), GameJson.encodeState(replayed.state))
    }
}

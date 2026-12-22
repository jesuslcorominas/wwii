package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.game.json.GameDocumentIssue
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.json.InvalidGameDocumentException
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.RuleBlock
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.SpecialSelection
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The rules config travels with the game: each preset, mixes of presets and custom values. */
class GameJsonRulesTest {
    private val scaled = TestRulesets.scaled()
    private val unitRolls = TestRulesets.unitRolls()

    private val configs: Map<String, RulesConfig> =
        TestRulesets.all().associate { it.id to it.config } +
            mapOf(
                "scaled with unit rolls transport and combat" to
                    scaled.build(mapOf(RuleBlock.TRANSPORT to unitRolls, RuleBlock.COMBAT to unitRolls)),
                "unit rolls with scaled turn order, keep playing" to
                    unitRolls.build(mapOf(RuleBlock.TURN_ORDER to scaled), AfterLastTurn.KEEP_PLAYING),
                "every special" to unitRolls.config.copy(specials = SpecialSelection.All),
            )

    private fun startWith(config: RulesConfig): Pair<GameEngine, GameState> {
        val engine = TestGames.engine(StandardRuleset(config))
        return engine to engine.startPlaced(seed = 1939)
    }

    @Test
    fun theConfigRoundTripsWithTheState() {
        for ((name, config) in configs) {
            val (_, start) = startWith(config)

            val decoded = GameJson.decodeState(GameJson.encodeState(start))

            assertEquals(config, decoded.rules, name)
            assertEquals(start, decoded, name)
            assertEquals(GameJson.encodeState(start), GameJson.encodeState(decoded), name)
        }
    }

    @Test
    fun aSavedGameReplaysWithTheRulesItWasPlayedWith() {
        val sides = listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.AXIS, Side.AXIS)
        for ((name, config) in configs) {
            val (engine, start) = startWith(config)
            val actions = sides.map { GameAction.EndPhase(it) }
            val played = assertIs<ReplayResult.Completed>(engine.replay(start, actions), name).state

            val loaded =
                GameJson.decodeSavedGame(
                    GameJson.encodeSavedGame(SavedGame(start, actions), prettyPrint = true),
                )

            assertEquals(config, loaded.initial.rules, name)
            assertEquals(played, assertIs<ReplayResult.Completed>(engine.replay(loaded), name).state, name)
        }
    }

    @Test
    fun aGameLoadedWithOtherRulesIsRejectedByTheEngine() {
        val (_, scaledStart) = startWith(scaled.config)
        val loaded = GameJson.decodeState(GameJson.encodeState(scaledStart))
        val keepPlaying = TestGames.engine(StandardRuleset(scaled.build(afterLastTurn = AfterLastTurn.KEEP_PLAYING)))

        assertEquals(
            ActionResult.Rejected(EngineRejection.RulesMismatch(listOf("victory"))),
            keepPlaying.apply(loaded, GameAction.EndPhase(Side.AXIS)),
        )
    }

    @Test
    fun theDocumentHoldsTheValuesNotThePresetName() {
        val (_, start) = startWith(unitRolls.config)
        val text = GameJson.encodeState(start)

        assertTrue("\"rules\":{" in text, text)
        assertTrue("\"system\":{\"type\":\"unit_rolls\"" in text, text)
        assertTrue("\"straitBridge\":{\"countersPerTurn\":2,\"cost\":1}" in text, text)
        assertFalse("test-unit-rolls" in text, text)
    }

    @Test
    fun invalidRulesAreAMalformedDocument() {
        val (_, start) = startWith(unitRolls.config)
        val valid = GameJson.encodeState(start)
        val broken =
            listOf(
                valid.replace("\"navalCapacity\":2", "\"navalCapacity\":0"),
                valid.replace("\"forceRatio\":3", "\"forceRatio\":1"),
                valid.replace("\"fromTurn\":2", "\"fromTurn\":9"),
                valid.replace("\"type\":\"unit_rolls\"", "\"type\":\"coin_flip\""),
                valid.replace(",\"riverDefenseBonus\":1", ""),
            )

        for (text in broken) {
            assertTrue(text != valid, "the replacement must apply")
            val error = assertFailsWith<InvalidGameDocumentException>(text) { GameJson.decodeState(text) }
            assertIs<GameDocumentIssue.MalformedDocument>(error.issues.single(), text)
        }
    }
}

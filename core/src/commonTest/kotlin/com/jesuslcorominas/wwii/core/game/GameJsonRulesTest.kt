package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.game.json.GameDocumentIssue
import com.jesuslcorominas.wwii.core.game.json.GameJson
import com.jesuslcorominas.wwii.core.game.json.InvalidGameDocumentException
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.AfterLastTurn
import com.jesuslcorominas.wwii.core.ruleset.RuleBlock
import com.jesuslcorominas.wwii.core.ruleset.RulesConfig
import com.jesuslcorominas.wwii.core.ruleset.RulesPreset
import com.jesuslcorominas.wwii.core.ruleset.SpecialSelection
import com.jesuslcorominas.wwii.core.setup.SpecialId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The rules config travels with the game: every preset, mixes of presets and custom values. */
class GameJsonRulesTest {
    private val configs: Map<String, RulesConfig> =
        RulesPreset.entries.associate { it.id to it.config } +
            mapOf(
                "classic with advanced transport and combat" to
                    RulesPreset.build(
                        RulesPreset.CLASSIC,
                        mapOf(RuleBlock.TRANSPORT to RulesPreset.ADVANCED, RuleBlock.COMBAT to RulesPreset.ADVANCED),
                    ),
                "advanced with classic turn order, keep playing" to
                    RulesPreset.build(
                        RulesPreset.ADVANCED,
                        mapOf(RuleBlock.TURN_ORDER to RulesPreset.CLASSIC),
                        AfterLastTurn.KEEP_PLAYING,
                    ),
                "some specials" to
                    RulesPreset.ADVANCED.config.copy(
                        specials = SpecialSelection.Only(setOf(SpecialId("b"), SpecialId("a"))),
                    ),
            )

    private fun startWith(config: RulesConfig): Pair<GameEngine, GameState> {
        val engine = TestGames.engine(StandardRuleset(config))
        return engine to engine.start(seed = 1939)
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
        for ((name, config) in configs) {
            val (engine, start) = startWith(config)
            val actions =
                List(4) { GameAction.EndPhase(listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES, Side.AXIS)[it]) }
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
        val (_, classicStart) = startWith(RulesPreset.CLASSIC.config)
        val loaded = GameJson.decodeState(GameJson.encodeState(classicStart))
        val advancedEngine = TestGames.engine(StandardRuleset(RulesPreset.ADVANCED.config))

        assertEquals(
            ActionResult.Rejected(EngineRejection.ContextMismatch("rules", "advanced", "classic")),
            advancedEngine.apply(loaded, GameAction.EndPhase(Side.AXIS)),
        )
    }

    @Test
    fun theDocumentHoldsTheValuesNotThePresetName() {
        val (_, start) = startWith(RulesPreset.ADVANCED.config)
        val text = GameJson.encodeState(start)

        assertTrue("\"rules\":{" in text, text)
        assertTrue("\"system\":{\"type\":\"unit_rolls\"" in text, text)
        assertTrue("\"straitBridge\":{\"countersPerTurn\":2,\"cost\":1}" in text, text)
        assertFalse("\"advanced\"" in text, text)
    }

    @Test
    fun invalidRulesAreAMalformedDocument() {
        val (_, start) = startWith(RulesPreset.ADVANCED.config)
        val valid = GameJson.encodeState(start)
        val broken =
            listOf(
                valid.replace("\"navalCapacity\":2", "\"navalCapacity\":0"),
                valid.replace("\"forceRatio\":3", "\"forceRatio\":1"),
                valid.replace("\"minimum\":20", "\"minimum\":99"),
                valid.replace("\"fromTurn\":8", "\"fromTurn\":20"),
                valid.replace("\"type\":\"unit_rolls\"", "\"type\":\"coin_flip\""),
                valid.replace("\"cityCapture\":\"occupied_at_end_of_turn\"", "\"cityCapture\":\"never\""),
                valid.replace(",\"riverDefenseBonus\":1", ""),
                valid.replace(
                    "\"specials\":{\"type\":\"all\"}",
                    "\"specials\":{\"type\":\"only\",\"ids\":[\"x\",\"x\"]}",
                ),
            )

        for (text in broken) {
            assertTrue(text != valid, "the replacement must apply")
            val error = assertFailsWith<InvalidGameDocumentException>(text) { GameJson.decodeState(text) }
            assertIs<GameDocumentIssue.MalformedDocument>(error.issues.single(), text)
        }
    }
}

package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.json.InvalidRulesetException
import com.jesuslcorominas.mesademando.core.ruleset.json.RulesJson
import com.jesuslcorominas.mesademando.core.ruleset.json.RulesetIssue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RulesJsonTest {
    @Test
    fun presetsRoundTrip() {
        for (preset in TestRulesets.all()) {
            assertEquals(preset, RulesJson.decode(RulesJson.encode(preset)), preset.id)
            assertEquals(preset, RulesJson.decode(RulesJson.encode(preset, prettyPrint = true)), preset.id)
        }
    }

    @Test
    fun theFixturesDecodeToTheirValues() {
        val scaled = TestRulesets.scaled()
        assertEquals("test-scaled", scaled.id)
        assertEquals(CombatSystem.ScaledDie(listOf(2, 3, 3, 4, 4, 5), 2), scaled.config.combat.system)
        assertEquals(null, scaled.config.transport.straitBridge)
        val unitRolls = TestRulesets.unitRolls()
        assertEquals(StraitBridge(2, 1), unitRolls.config.transport.straitBridge)
        assertEquals(8, unitRolls.config.combat.combinedAttack.bothAttackersLostFrom)
        assertIs<TurnOrderRule.Initiative>(unitRolls.config.turnOrder.ruleFor(2))
    }

    @Test
    fun theOrderIsOptionalAndRoundTrips() {
        val scaled = TestRulesets.scaled()
        // Without the key the preset goes last, and that default is not written: the files of version 2 read
        // as before.
        assertEquals(RulesPreset.LAST, scaled.order)
        assertTrue("\"order\"" !in RulesJson.encode(scaled))

        val placed = scaled.copy(order = 3)
        assertTrue("\"order\":3" in RulesJson.encode(placed))
        assertEquals(placed, RulesJson.decode(RulesJson.encode(placed)))
    }

    @Test
    fun theSidesOfAMajorityAreOptionalAndRoundTrip() {
        val preset = TestRulesets.unitRolls()
        // Without sides the key is not written: the files of version 2 read as before.
        assertTrue("\"minimum\":3}" in RulesJson.encode(preset))

        val conditions =
            preset.config.cityVictory.conditions.map { condition ->
                (condition as? CityVictoryCondition.HoldAtLeastAtEnd)
                    ?.copy(sides = setOf(Side.USSR, Side.WESTERN_ALLIES)) ?: condition
            }
        val sided = preset.copy(config = preset.config.copy(cityVictory = CityVictoryRules(conditions)))
        val text = RulesJson.encode(sided)

        assertTrue("\"minimum\":3,\"sides\":[\"western_allies\",\"ussr\"]" in text, text)
        assertEquals(sided, RulesJson.decode(text))
    }

    @Test
    fun specialIdsAreWrittenInOrder() {
        val text = RulesJson.encode(TestRulesets.unitRolls())

        assertTrue("\"ids\":[\"key-cities\",\"late-bravo\"]" in text, text)
    }

    @Test
    fun unsupportedVersionIsRejected() {
        // Version 1 had no die for the initiative; there are no version 1 presets outside the repo.
        for (version in listOf(1, 3)) {
            val text =
                RulesJson.encode(TestRulesets.scaled()).replace("\"formatVersion\":2", "\"formatVersion\":$version")

            val error = assertFailsWith<InvalidRulesetException> { RulesJson.decode(text) }

            assertEquals(listOf(RulesetIssue.UnsupportedFormatVersion(version, 2)), error.issues)
        }
    }

    @Test
    fun malformedDocumentsAreRejected() {
        val valid = RulesJson.encode(TestRulesets.unitRolls())
        val broken =
            listOf(
                "not json",
                "[]",
                "{}",
                """{"formatVersion":2}""",
                valid.replace("\"id\":\"test-unit-rolls\"", "\"id\":\" \""),
                valid.replace("\"formatVersion\":2", "\"formatVersion\":2,\"extra\":true"),
                valid.replace("\"navalCapacity\":2", "\"navalCapacity\":0"),
                valid.replace("\"forceRatio\":3", "\"forceRatio\":1"),
                valid.replace("\"minimum\":3", "\"minimum\":9"),
                valid.replace("\"minimum\":3", "\"minimum\":3,\"sides\":[]"),
                valid.replace("\"minimum\":3", "\"minimum\":3,\"sides\":[\"neutral\"]"),
                valid.replace("\"minimum\":3", "\"minimum\":3,\"sides\":[\"axis\",\"axis\"]"),
                valid.replace("\"minimum\":3", "\"minimum\":3,\"sides\":[\"allies\"]"),
                valid.replace("\"fromTurn\":2", "\"fromTurn\":7"),
                valid.replace("\"type\":\"unit_rolls\"", "\"type\":\"coin_flip\""),
                valid.replace("\"cityCapture\":\"occupied_at_end_of_turn\"", "\"cityCapture\":\"never\""),
                valid.replace(",\"riverDefenseBonus\":1", ""),
                valid.replace("\"ids\":[\"key-cities\",\"late-bravo\"]", "\"ids\":[\"x\",\"x\"]"),
                valid.replace("\"sides\":[\"western_allies\",", "\"sides\":[\"neutral\","),
                valid.replace("\"faces\":[1,2,3,4,5,6]", "\"faces\":[1]"),
                valid.replace(",\"faces\":[1,2,3,4,5,6]", ""),
            )

        for (text in broken) {
            assertTrue(text != valid, "the replacement must apply")
            val error = assertFailsWith<InvalidRulesetException>(text) { RulesJson.decode(text) }
            assertIs<RulesetIssue.MalformedDocument>(error.issues.single(), text)
        }
    }
}

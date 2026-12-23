package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.SpecialId
import com.jesuslcorominas.mesademando.core.setup.TestSetups
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals

class RulesContextValidatorTest {
    private val catalog = TestCatalogs.valid()
    private val map = TestMaps.valid()
    private val setup = TestSetups.valid()

    private fun validate(config: RulesConfig) = RulesContextValidator.validate(config, catalog, map, setup)

    @Test
    fun theTestPresetsFitTheTestData() {
        for (preset in TestRulesets.all()) {
            assertEquals(emptyList(), validate(preset.config), preset.id)
        }
    }

    @Test
    fun everyUnknownReferenceIsReported() {
        val config =
            TestRulesets.unitRolls().config.copy(
                warEntry =
                    WarEntryRules(
                        listOf(
                            DelayedEntry(NationId("AA"), 2, true),
                            DelayedEntry(NationId("CC"), 3, false),
                            DelayedEntry(NationId("ZZ"), 2, true),
                        ),
                    ),
                cityVictory =
                    CityVictoryRules(
                        listOf(
                            CityVictoryCondition.HoldAll(listOf(CityId("alfa-city"), CityId("atlantis"))),
                            CityVictoryCondition.HoldAtLeastAtEnd(listOf(CityId("atlantis"), CityId("bravo-city")), 1),
                        ),
                    ),
                specials = SpecialSelection.Only(setOf(SpecialId("late-bravo"), SpecialId("ghost"))),
            )

        assertEquals(
            listOf(
                RulesContextIssue.UnknownNation(NationId("ZZ")),
                RulesContextIssue.UnknownCity(CityId("atlantis")),
                RulesContextIssue.UnknownSpecial(SpecialId("ghost")),
            ),
            validate(config),
        )
    }

    @Test
    fun theTurnOrderMustMakeEverySideWithNationsPlayWithinTheCampaign() {
        val tieBreak = InitiativeTieBreak.REVERSE_PREVIOUS_ORDER
        val order =
            TurnOrder(
                listOf(
                    // The test catalog has Axis and Western Allies nations, no USSR ones; the setup has 4 turns.
                    TurnOrderSegment(1, TurnOrderRule.Fixed(listOf(Side.AXIS, Side.WESTERN_ALLIES))),
                    TurnOrderSegment(2, TurnOrderRule.Fixed(listOf(Side.AXIS))),
                    TurnOrderSegment(
                        3,
                        TurnOrderRule.Initiative(
                            listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR),
                            tieBreak,
                            (1..6).toList(),
                        ),
                    ),
                    TurnOrderSegment(5, TurnOrderRule.Fixed(listOf(Side.WESTERN_ALLIES, Side.AXIS))),
                ),
            )

        assertEquals(
            listOf(
                RulesContextIssue.SideMissingFromTurnOrder(Side.WESTERN_ALLIES, 2),
                RulesContextIssue.SideWithoutNations(Side.USSR, 3),
                RulesContextIssue.TurnOrderSegmentAfterLastTurn(5, 4),
            ),
            validate(TestRulesets.scaled().config.copy(turnOrder = order)),
        )
    }

    @Test
    fun aDelayedEntryAfterTheLastTurnIsReported() {
        val config =
            TestRulesets.scaled().config.copy(
                warEntry =
                    WarEntryRules(
                        listOf(DelayedEntry(NationId("AA"), 5, true), DelayedEntry(NationId("CC"), 4, false)),
                    ),
            )

        assertEquals(listOf(RulesContextIssue.EntryAfterLastTurn(NationId("AA"), 5, 4)), validate(config))
    }

    /** Entries and segments after the last turn of a short scenario: AA and CC enter in turn 5, a segment starts in 5. */
    private val lateSchedule =
        TestRulesets.scaled().config.copy(
            warEntry =
                WarEntryRules(listOf(DelayedEntry(NationId("AA"), 5, true), DelayedEntry(NationId("CC"), 5, false))),
            turnOrder =
                TurnOrder(
                    listOf(
                        TurnOrderSegment(1, TurnOrderRule.Fixed(listOf(Side.AXIS, Side.WESTERN_ALLIES))),
                        TurnOrderSegment(5, TurnOrderRule.Fixed(listOf(Side.WESTERN_ALLIES, Side.AXIS))),
                    ),
                ),
        )

    private fun scenario(fields: String) =
        SetupJson.decode(
            """
            {
              "formatVersion": 2, "id": "test-scenario", "name": "Test scenario", "catalog": "test-small",
              "lastTurn": 3, $fields
              "deployment": [ { "nation": "AA", "territory": "AA", "land": 1 } ],
              "reinforcements": [], "specials": []
            }
            """,
            catalog,
        )

    @Test
    fun aScenarioAdmitsEntriesAndSegmentsAfterItsLastTurn() {
        for (fields in listOf("\"firstTurn\": 2,", "\"region\": [\"AA\"],", "\"nations\": [\"AA\", \"CC\"],")) {
            assertEquals(
                emptyList(),
                RulesContextValidator.validate(lateSchedule, catalog, map, scenario(fields)),
                fields,
            )
        }
    }

    @Test
    fun aSetupShapedAsACampaignStillReportsThem() {
        assertEquals(
            listOf(
                RulesContextIssue.EntryAfterLastTurn(NationId("AA"), 5, 3),
                RulesContextIssue.EntryAfterLastTurn(NationId("CC"), 5, 3),
                RulesContextIssue.TurnOrderSegmentAfterLastTurn(5, 3),
            ),
            RulesContextValidator.validate(lateSchedule, catalog, map, scenario("")),
        )
    }

    @Test
    fun anEntryOfAnInactiveNationIsNotCheckedAgainstTheTurns() {
        val issues = RulesContextValidator.validate(lateSchedule, catalog, map, scenario("\"nations\": [\"AA\"],"))

        assertEquals(emptyList(), issues.filterIsInstance<RulesContextIssue.EntryAfterLastTurn>())
    }

    @Test
    fun aNeutralCannotHaveADelayedEntry() {
        val withNeutral = TestCatalogs.withUnplacedNeutral()
        val config =
            TestRulesets.scaled().config.copy(
                warEntry =
                    WarEntryRules(
                        listOf(DelayedEntry(NationId("CC"), 3, false), DelayedEntry(NationId("DD"), 2, true)),
                    ),
            )

        assertEquals(
            listOf(RulesContextIssue.DelayedNeutral(NationId("DD"))),
            RulesContextValidator.validate(config, withNeutral, map, setup),
        )
    }

    @Test
    fun aLateEntryNationNeedsAnEntryTurn() {
        val config =
            TestRulesets.scaled().config.copy(
                warEntry = WarEntryRules(listOf(DelayedEntry(NationId("AA"), 3, true))),
            )

        assertEquals(listOf(RulesContextIssue.LateEntryWithoutTurn(NationId("CC"))), validate(config))
    }

    private fun deployingAbroad(fields: String) =
        SetupJson.decode(
            """
            {
              "formatVersion": 2, "id": "test-abroad", "name": "Test abroad", "catalog": "test-small",
              "lastTurn": 4, $fields
              "deployment": [
                { "nation": "AA", "territory": "AA", "land": 1 },
                { "nation": "BB", "territory": "AA", "land": 1 }
              ],
              "reinforcements": [], "specials": []
            }
            """,
            catalog,
        )

    private val bravoEntersInTurn3 =
        TestRulesets.scaled().config.copy(
            warEntry =
                WarEntryRules(
                    listOf(DelayedEntry(NationId("BB"), 3, false), DelayedEntry(NationId("CC"), 3, false)),
                ),
        )

    @Test
    fun aNationOutOfTheWarDeploysOnlyAtHome() {
        assertEquals(
            listOf(RulesContextIssue.OutOfWarDeploysAbroad(NationId("BB"), TerritoryId("AA"))),
            RulesContextValidator.validate(bravoEntersInTurn3, catalog, map, deployingAbroad("")),
            "a delayed entry still to come",
        )
        assertEquals(
            emptyList(),
            RulesContextValidator
                .validate(bravoEntersInTurn3, catalog, map, deployingAbroad("\"firstTurn\": 4,"))
                .filterIsInstance<RulesContextIssue.OutOfWarDeploysAbroad>(),
            "the entry came before the first turn",
        )
        assertEquals(
            emptyList(),
            validate(TestRulesets.scaled().config).filterIsInstance<RulesContextIssue.OutOfWarDeploysAbroad>(),
            "at war from the start, a nation deploys where the setup says",
        )
    }

    @Test
    fun aScenarioNationThatStartsOutOfTheWarDeploysOnlyAtHome() {
        val status =
            """
            "nations": ["AA", "BB"],
            "nationStatus": [
              { "nation": "AA", "side": "axis", "atWar": true },
              { "nation": "BB", "side": "axis", "atWar": %s }
            ],
            """
        val config = TestRulesets.scaled().config

        assertEquals(
            listOf(RulesContextIssue.OutOfWarDeploysAbroad(NationId("BB"), TerritoryId("AA"))),
            RulesContextValidator
                .validate(config, catalog, map, deployingAbroad(status.replace("%s", "false")))
                .filterIsInstance<RulesContextIssue.OutOfWarDeploysAbroad>(),
        )
        assertEquals(
            emptyList(),
            RulesContextValidator
                .validate(config, catalog, map, deployingAbroad(status.replace("%s", "true")))
                .filterIsInstance<RulesContextIssue.OutOfWarDeploysAbroad>(),
        )
    }

    @Test
    fun allAndNoneNameNoSpecial() {
        for (selection in listOf(SpecialSelection.All, SpecialSelection.None)) {
            assertEquals(emptyList(), validate(TestRulesets.scaled().config.copy(specials = selection)))
        }
    }
}

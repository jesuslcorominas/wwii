package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.catalog.TestCatalogs
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.TestMaps
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.setup.SpecialId
import com.jesuslcorominas.wwii.core.setup.TestSetups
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

    @Test
    fun allAndNoneNameNoSpecial() {
        for (selection in listOf(SpecialSelection.All, SpecialSelection.None)) {
            assertEquals(emptyList(), validate(TestRulesets.scaled().config.copy(specials = selection)))
        }
    }
}

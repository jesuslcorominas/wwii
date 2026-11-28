package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.catalog.TestCatalogs
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.TestMaps
import com.jesuslcorominas.wwii.core.nation.NationId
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
                        listOf(DelayedEntry(NationId("AA"), 2, true), DelayedEntry(NationId("ZZ"), 2, true)),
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
    fun allAndNoneNameNoSpecial() {
        for (selection in listOf(SpecialSelection.All, SpecialSelection.None)) {
            assertEquals(emptyList(), validate(TestRulesets.scaled().config.copy(specials = selection)))
        }
    }
}

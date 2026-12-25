package com.jesuslcorominas.mesademando.ui.rulebook

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryRules
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_cities_none
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_hold_all
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_hold_at_end
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_hold_at_end_sides
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_surrender
import org.jetbrains.compose.resources.StringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The victory chapter read inside a scenario that has city conditions of its own. */
class RulebookScenarioVictoryTest {
    private val scenario: PlayableSetup =
        GameLibrary
            .of(TestData.withTestScenario())
            .setups
            .single { it.setup.id == TestData.TEST_SCENARIO }

    private val cityTexts: Set<StringResource> =
        setOf(
            Res.string.rb_victory_hold_all,
            Res.string.rb_victory_hold_at_end,
            Res.string.rb_victory_hold_at_end_sides,
            Res.string.rb_victory_cities_none,
        )

    /** Rules with a condition the scenario does not have, so that both can be told apart. */
    private val ownCities = assertNotNull(scenario.setup.victory)
    private val otherCity =
        scenario.map.hexes
            .mapNotNull { it.city?.id }
            .first { id -> ownCities.none { id in it.cities } }
    private val rules =
        scenario.presets.first().config.copy(
            cityVictory = CityVictoryRules(listOf(CityVictoryCondition.HoldAll(listOf(otherCity)))),
        )
    private val otherRules = rules.copy(cityVictory = CityVictoryRules(emptyList()))

    private fun citySections(): List<RuleSection> =
        Rulebook
            .chapters(
                RulebookSource(rules, listOf(rules, otherRules), scenario.map, scenario.catalog, scenario.setup),
            ).single { it.id == ChapterId.VICTORY }
            .sections
            .filter { it.text in cityTexts }

    @Test
    fun theRulebookOfAScenarioTellsItsOwnCityConditions() {
        val told =
            citySections().map { section ->
                section.args
                    .filterIsInstance<RuleArg.Names>()
                    .single()
                    .names
            }
        val expected =
            ownCities.map { condition ->
                condition.cities.map { id ->
                    assertNotNull(
                        scenario.map
                            .cityHex(id)
                            ?.let(scenario.map::hex)
                            ?.city,
                    ).name
                }
            }

        assertEquals(expected, told)
    }

    @Test
    fun theRulebookNamesThePowersThatCountForTheSurrender() {
        val context = GameContext(scenario.map, scenario.catalog, scenario.setup, StandardRuleset(rules))
        val expected =
            VictoryGoals.of(context).surrenders.map { goal ->
                goal.coalition to goal.nations.map { scenario.catalog.nation(it)!!.name }
            }
        // The menu reads it with the whole map and a game with the part it is played on.
        for (map in listOf(scenario.map, context.map)) {
            val told =
                Rulebook
                    .chapters(RulebookSource(rules, listOf(rules), map, scenario.catalog, scenario.setup))
                    .flatMap { it.sections }
                    .filter { it.text == Res.string.rb_victory_surrender }
                    .map { section ->
                        section.args
                            .filterIsInstance<RuleArg.OfSides>()
                            .single()
                            .sides to
                            section.args
                                .filterIsInstance<RuleArg.Names>()
                                .single()
                                .names
                    }
            assertEquals(expected, told)
        }
    }

    @Test
    fun conditionsFixedByTheScenarioDoNotChangeBetweenPresets() {
        assertTrue(citySections().none { it.varies })
    }
}

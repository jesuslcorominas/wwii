package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesContextValidator
import com.jesuslcorominas.mesademando.core.victory.Victory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The scenarios of `data/setup/` against the real data: their turns, area, nations and sides, that they fit the map
 * and both rulesets, and that nobody has won before playing.
 */
class InitialScenariosSetupTest {
    private val catalog = Europe1939AiWorld.catalog
    private val map = Europe1939AiWorld.map
    private val scenarios = Europe1939AiWorld.scenarios.associateBy { it.id }

    private class Expected(
        val turns: IntRange,
        val region: List<String>,
        val nations: List<String>,
        val sides: Set<Side>,
    )

    private val expected =
        mapOf(
            "francia-1940" to
                Expected(
                    3..6,
                    listOf("DEU", "NLD", "BEL", "FRA", "GBR"),
                    listOf("DEU", "NLD", "BEL", "FRA", "GBR"),
                    setOf(Side.AXIS, Side.WESTERN_ALLIES),
                ),
            "barbarroja-1941" to
                Expected(
                    6..10,
                    listOf("POL", "SUN-BAL", "SUN", "ROU", "FIN"),
                    listOf("DEU", "ROU", "FIN", "SUN", "POL"),
                    setOf(Side.AXIS, Side.USSR),
                ),
            "norte-africa-1941" to
                Expected(
                    5..10,
                    listOf("ITA-LBY", "GBR-EGY"),
                    listOf("ITA", "DEU", "GBR"),
                    setOf(Side.AXIS, Side.WESTERN_ALLIES),
                ),
        )

    @Test
    fun theDataOfferTheThreeScenarios() {
        assertEquals(expected.keys, scenarios.keys)
    }

    @Test
    fun eachScenarioHasItsTurnsAreaNationsAndSides() {
        for ((id, want) in expected) {
            val setup = scenarios.getValue(id)
            assertEquals(want.turns, setup.firstTurn..setup.lastTurn, id)
            assertTrue(setup.turnCount in 4..6, id)
            assertEquals(want.region.map(::TerritoryId), setup.region, id)
            assertEquals(want.nations.map(::NationId), setup.activeNations, id)
            assertEquals(want.sides, setup.playingSides(catalog), id)
            assertNotNull(setup.calendar, id)
            assertTrue(setup.description?.isNotBlank() == true, id)
            // Every nation that takes part starts at war, on the side it plays.
            assertEquals(setup.activeNations!!.toSet(), setup.initialStatus.keys, id)
            assertTrue(setup.initialStatus.values.all { it.atWar }, id)
        }
    }

    @Test
    fun eachScenarioFitsTheMapAndBothRulesets() {
        for (setup in scenarios.values) {
            assertEquals(emptyList(), SetupMapValidator.validate(setup, catalog, map), setup.id)
            for (preset in Europe1939Rulesets.all) {
                assertEquals(
                    emptyList(),
                    RulesContextValidator.validate(preset.config, catalog, map, setup),
                    "${setup.id}/${preset.id}",
                )
            }
        }
    }

    @Test
    fun theCityConditionsMixBothSidesAndTheMajorityAlwaysHasAWinner() {
        for (setup in scenarios.values) {
            val victory = assertNotNull(setup.victory, setup.id)
            val majority = victory.filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>().single()
            assertEquals(1, majority.cities.size % 2, "${setup.id}: odd list")
            assertEquals(majority.cities.size / 2 + 1, majority.minimum, "${setup.id}: half plus one")
            assertTrue(victory.filterIsInstance<CityVictoryCondition.HoldAll>().isNotEmpty(), setup.id)
        }
    }

    @Test
    fun nobodyHasWonBeforePlaying() {
        for (setup in scenarios.values) {
            for (preset in Europe1939Rulesets.all) {
                val context = Europe1939AiWorld.context(setup, preset)
                val state = Europe1939AiWorld.afterDeployment(context)
                val label = "${setup.id}/${preset.id}"
                assertEquals(setup.firstTurn, state.turn, label)
                assertNull(Victory.judge(context, state), label)
                // No coalition holds a whole list of key cities when the game starts.
                val coalitions = Victory.coalitions(context)
                for (holdAll in setup.victory!!.filterIsInstance<CityVictoryCondition.HoldAll>()) {
                    for (coalition in coalitions) {
                        val held = holdAll.cities.count { state.controllerOf(it) in coalition }
                        assertTrue(held < holdAll.cities.size, "$label: $coalition holds ${holdAll.cities}")
                    }
                }
            }
        }
    }
}

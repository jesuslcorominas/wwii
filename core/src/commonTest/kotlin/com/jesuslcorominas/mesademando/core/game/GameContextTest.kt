package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.nation.BELLIGERENT_SIDES
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.setup.ScenarioMap
import com.jesuslcorominas.mesademando.core.setup.TestSetups
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What the context works out from the scenario of the setup: playable area, sides that play, city conditions. */
class GameContextTest {
    private val fullMap = TestMaps.valid()
    private val catalog = TestCatalogs.valid()

    private fun hexes(vararg coords: Pair<Int, Int>) = coords.map { (q, r) -> HexCoord(q, r) }.toSet()

    private val bravoScenario =
        """
        {
          "formatVersion": 2, "id": "test-bravo", "name": "Bravo scenario", "catalog": "test-small",
          "lastTurn": 4, "region": ["BB"], "nations": ["BB"],
          "victory": [ { "type": "hold_all", "cities": ["bravo-city"] } ],
          "deployment": [ { "nation": "BB", "territory": "BB", "land": 1 } ],
          "reinforcements": [], "specials": []
        }
        """

    @Test
    fun theAreaIsTheLandOfTheRegionAndTheWaterNextToIt() {
        val area = ScenarioMap.crop(fullMap, listOf(TerritoryId("BB")))

        val land = hexes(3 to 0, 4 to 0, 3 to 1, 4 to 1)
        val water = hexes(5 to 0, 5 to 1, 2 to 2, 3 to 2, 4 to 2)
        assertEquals(land + water, area.hexes.map { it.coord }.toSet())
        assertEquals(listOf(TerritoryId("BB")), area.territories.map { it.id })
        assertEquals(fullMap.id, area.id)
        assertEquals(fullMap.name, area.name)
    }

    @Test
    fun riversAndStraitsWithAnEndOutsideAreLeftOut() {
        val area = ScenarioMap.crop(fullMap, listOf(TerritoryId("BB")))

        assertTrue(area.rivers.isEmpty())
        assertNull(area.hex(HexCoord(2, 2))?.strait)
        assertFalse(area.isStrait(HexCoord(2, 2)))
    }

    @Test
    fun riversAndStraitsWithBothEndsInsideStay() {
        val area = ScenarioMap.crop(fullMap, listOf(TerritoryId("AA"), TerritoryId("BB"), TerritoryId("BC")))

        assertEquals(fullMap.rivers, area.rivers)
        assertNotNull(area.hex(HexCoord(2, 2))?.strait)
        // Only the open sea far from any land is left out.
        assertEquals(fullMap.hexes.size - 2, area.hexes.size)
    }

    @Test
    fun withoutRegionTheGameIsPlayedOnTheWholeMap() {
        val context = GameContext(fullMap, catalog, TestSetups.valid(), StandardRuleset(TestRulesets.scaled().config))

        assertSame(context.fullMap, context.map)
        assertSame(fullMap, ScenarioMap.crop(fullMap, null))
    }

    @Test
    fun withRegionTheGameIsPlayedOnTheAreaAndTheWholeMapIsKept() {
        val setup = SetupJson.decode(bravoScenario, catalog)
        val context = GameContext(fullMap, catalog, setup, StandardRuleset(TestRulesets.scaled().config))

        assertSame(fullMap, context.fullMap)
        assertEquals(ScenarioMap.crop(fullMap, setup.region), context.map)
        assertFalse(HexCoord(0, 0) in context.map)
        assertTrue(HexCoord(0, 0) in context.fullMap)
    }

    @Test
    fun onlyTheSidesOfTheActiveNationsPlay() {
        val campaign = GameContext(fullMap, catalog, TestSetups.valid(), StandardRuleset(TestRulesets.scaled().config))
        val scenario =
            GameContext(
                fullMap,
                catalog,
                SetupJson.decode(bravoScenario, catalog),
                StandardRuleset(TestRulesets.scaled().config),
            )

        assertEquals(BELLIGERENT_SIDES, campaign.playingSides)
        assertEquals(listOf(Side.WESTERN_ALLIES), scenario.playingSides)
        assertEquals(listOf(Side.WESTERN_ALLIES), scenario.turnSequence.first().order)
    }

    @Test
    fun theCityConditionsOfTheScenarioReplaceThoseOfTheRules() {
        val rules = StandardRuleset(TestRulesets.unitRolls().config)
        val campaign = GameContext(fullMap, catalog, TestSetups.valid(), rules)
        val scenario =
            GameContext(
                fullMap,
                catalog,
                SetupJson.decode(bravoScenario, catalog),
                StandardRuleset(TestRulesets.scaled().config),
            )

        assertEquals(rules.config.cityVictory.conditions, campaign.cityVictory)
        assertEquals(listOf(CityVictoryCondition.HoldAll(listOf(CityId("bravo-city")))), scenario.cityVictory)
    }
}

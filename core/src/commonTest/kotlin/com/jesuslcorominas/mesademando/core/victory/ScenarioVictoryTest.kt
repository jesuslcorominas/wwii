package com.jesuslcorominas.wwii.core.victory

import com.jesuslcorominas.wwii.core.catalog.TestCatalogs
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameResult
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.StandardRuleset
import com.jesuslcorominas.wwii.core.game.TestGames
import com.jesuslcorominas.wwii.core.game.TurnPosition
import com.jesuslcorominas.wwii.core.game.VictoryReason
import com.jesuslcorominas.wwii.core.game.startPlaced
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.TestMaps
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.TestRulesets
import com.jesuslcorominas.wwii.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Victory in a scenario on the test map, with the rules of two city conditions (hold Alfa City and Bravo City,
 * or three of four cities at the end). The scenario plays Alfa (axis) against Bravo (western allies).
 */
class ScenarioVictoryTest {
    private val catalog = TestCatalogs.valid()
    private val rules =
        StandardRuleset(TestRulesets.scaled().config.copy(cityVictory = TestRulesets.unitRolls().config.cityVictory))
    private val bravoCity = CityId("bravo-city")
    private val bravoPort = CityId("bravo-port")
    private val alfaCity = CityId("alfa-city")

    private fun context(victory: String?): GameContext {
        val setup =
            SetupJson.decode(
                """
                {
                  "formatVersion": 2, "id": "test-scenario", "name": "Test scenario", "catalog": "test-small",
                  "lastTurn": 4, "region": ["AA", "BB"], "nations": ["AA", "BB"],
                  ${victory?.let { "\"victory\": $it," } ?: ""}
                  "deployment": [
                    { "nation": "AA", "territory": "AA", "land": 2 },
                    { "nation": "BB", "territory": "BB", "land": 1 }
                  ],
                  "reinforcements": [], "specials": []
                }
                """,
                catalog,
            )
        return GameContext(TestMaps.valid(), catalog, setup, rules)
    }

    private fun GameState.atTurn(turn: Int) =
        copy(position = TurnPosition(turn, Side.WESTERN_ALLIES, StandardRuleset.END))

    @Test
    fun theCityConditionsOfTheScenarioDecideAndThoseOfTheRulesDoNot() {
        val context = context("""[ { "type": "hold_all", "cities": ["alfa-city", "bravo-port"] } ]""")
        val start = GameEngine(context).startPlaced(seed = 1).atTurn(1)

        // Alfa holding both capitals meets the rules' condition, which the scenario replaced.
        val capitals = start.withCityOwner(bravoCity, NationId("AA"))
        assertNull(Victory.judge(context, capitals.withCityOwner(bravoPort, NationId("BB"))))

        val port = start.withCityOwner(bravoPort, NationId("AA"))
        assertEquals(GameResult.Won(listOf(Side.AXIS), VictoryReason.HOLD_ALL_CITIES, 1), Victory.judge(context, port))
    }

    @Test
    fun theMajorityOfTheScenarioCountsFromItsLastTurn() {
        val context =
            context("""[ { "type": "hold_at_least_at_end", "cities": ["alfa-city", "bravo-port"], "minimum": 2 } ]""")
        val start = GameEngine(context).startPlaced(seed = 1).withCityOwner(bravoPort, NationId("AA"))

        assertNull(Victory.judge(context, start.atTurn(3)))
        assertEquals(
            GameResult.Won(listOf(Side.AXIS), VictoryReason.HOLD_CITIES_AT_END, 4),
            Victory.judge(context, start.atTurn(4)),
        )
        assertEquals(listOf(alfaCity, bravoPort), Victory.objectiveCities(context, start).toList())
    }

    @Test
    fun withoutConditionsOfItsOwnTheScenarioKeepsThoseOfTheRules() {
        val context = context(victory = null)
        val start = GameEngine(context).startPlaced(seed = 1).atTurn(1)

        assertEquals(rules.config.cityVictory.conditions, context.cityVictory)
        assertEquals(
            GameResult.Won(listOf(Side.AXIS), VictoryReason.HOLD_ALL_CITIES, 1),
            Victory.judge(context, start.withCityOwner(bravoCity, NationId("AA"))),
        )
    }

    @Test
    fun onlyTheSidesThatPlayFormCoalitions() {
        val context = context(victory = null)

        assertEquals(listOf(listOf(Side.AXIS), listOf(Side.WESTERN_ALLIES)), Victory.coalitions(context))
        assertEquals(listOf(listOf(Side.AXIS), listOf(Side.WESTERN_ALLIES, Side.USSR)), Victory.coalitions())
    }

    @Test
    fun aSideWithoutActiveNationsDoesNotStopTheSurrenderOfTheRival() {
        val context = context("""[ { "type": "hold_all", "cities": ["alfa-city", "bravo-port"] } ]""")
        val start = GameEngine(context).startPlaced(seed = 1).atTurn(1)
        val alfaConquered = start.withCityOwner(alfaCity, NationId("BB"))

        assertEquals(
            GameResult.Won(listOf(Side.WESTERN_ALLIES), VictoryReason.SURRENDER, 1),
            Victory.judge(context, alfaConquered),
        )
    }

    @Test
    fun theCampaignKeepsItsCoalitions() {
        val campaign = TestGames.engine().context

        assertEquals(Victory.coalitions(), Victory.coalitions(campaign))
    }
}

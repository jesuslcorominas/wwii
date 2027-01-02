package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.AA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.ALFA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BB
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BRAVO_A
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RED
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RR
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryRules
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals

/** The goals of a game as the interface tells them, one test per kind of condition, on invented conditions. */
class VictoryGoalsTest {
    private val axis = listOf(Side.AXIS)
    private val allies = listOf(Side.WESTERN_ALLIES, Side.USSR)
    private val cities = listOf(ALFA, BRAVO_A, RED)

    private fun goals(
        vararg conditions: CityVictoryCondition,
        forceRatio: Int = 3,
        afterLastTurn: AfterLastTurn = AfterLastTurn.DRAW,
    ): VictoryGoals =
        VictoryGoals.of(
            ConquestWorld.context { config ->
                config.copy(
                    cityVictory = CityVictoryRules(conditions.toList()),
                    victory = config.victory.copy(forceRatio = forceRatio, afterLastTurn = afterLastTurn),
                )
            },
        )

    @Test
    fun theForceRatioAndTheLastTurnComeFromTheGame() {
        val goals = goals(forceRatio = 5)

        assertEquals(5, goals.forceRatio)
        assertEquals(4, goals.lastTurn)
    }

    @Test
    fun eachCoalitionSurrendersWithItsMajors() {
        assertEquals(
            listOf(SurrenderGoal(axis, listOf(AA)), SurrenderGoal(allies, listOf(BB, RR))),
            goals().surrenders,
        )
    }

    @Test
    fun withoutCityConditionsThereAreNoCityGoals() {
        val goals = goals()

        assertEquals(emptyList(), goals.keyCities)
        assertEquals(emptyList(), goals.endGoals)
    }

    @Test
    fun everyListOfKeyCitiesIsAGoal() {
        val goals =
            goals(CityVictoryCondition.HoldAll(listOf(ALFA, RED)), CityVictoryCondition.HoldAll(listOf(BRAVO_A)))

        assertEquals(listOf(listOf(ALFA, RED), listOf(BRAVO_A)), goals.keyCities)
        assertEquals(emptyList(), goals.endGoals)
    }

    @Test
    fun aGoalWithoutSidesIsOpenToEveryCoalition() {
        val goals = goals(CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 2))

        assertEquals(listOf(VictoryGoals.EndGoal(coalitions = null, minimum = 2, cities = cities)), goals.endGoals)
    }

    @Test
    fun aGoalWithSidesNamesTheWholeCoalitionsThatCanMeetIt() {
        val goals =
            goals(
                CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 1, sides = setOf(Side.AXIS)),
                // One side of the coalition is enough for it to apply to both.
                CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum = 3, sides = setOf(Side.USSR)),
            )

        assertEquals(
            listOf(
                VictoryGoals.EndGoal(listOf(axis), minimum = 1, cities = cities),
                VictoryGoals.EndGoal(listOf(allies), minimum = 3, cities = cities),
            ),
            goals.endGoals,
        )
    }

    @Test
    fun whatHappensAfterTheLastTurnComesFromTheRules() {
        assertEquals(AfterLastTurn.DRAW, goals().afterLastTurn)
        assertEquals(AfterLastTurn.KEEP_PLAYING, goals(afterLastTurn = AfterLastTurn.KEEP_PLAYING).afterLastTurn)
    }

    /** A scenario of Alfa (axis) against Bravo (western allies), without the USSR, with its own [victory]. */
    private fun scenario(victory: String): GameContext {
        val catalog = TestCatalogs.valid()
        val setup =
            SetupJson.decode(
                """
                {
                  "formatVersion": 2, "id": "test-scenario", "name": "Test scenario", "catalog": "test-small",
                  "lastTurn": 4, "region": ["AA", "BB"], "nations": ["AA", "BB"], "victory": $victory,
                  "deployment": [
                    { "nation": "AA", "territory": "AA", "land": 2 },
                    { "nation": "BB", "territory": "BB", "land": 1 }
                  ],
                  "reinforcements": [], "specials": []
                }
                """,
                catalog,
            )
        // These rules have city conditions of their own, which the scenario replaces.
        val rules = TestRulesets.scaled().config.copy(cityVictory = TestRulesets.unitRolls().config.cityVictory)
        return GameContext(TestMaps.valid(), catalog, setup, StandardRuleset(rules))
    }

    @Test
    fun theConditionsOfTheScenarioReplaceThoseOfTheRules() {
        val goals = VictoryGoals.of(scenario("""[ { "type": "hold_all", "cities": ["alfa-city", "bravo-port"] } ]"""))

        assertEquals(listOf(listOf(CityId("alfa-city"), CityId("bravo-port"))), goals.keyCities)
        assertEquals(emptyList(), goals.endGoals)
    }

    @Test
    fun aGoalNoCoalitionOfTheGameCanMeetIsLeftOut() {
        val goals =
            VictoryGoals.of(
                scenario(
                    """
                    [
                      { "type": "hold_at_least_at_end", "cities": ["alfa-city"], "minimum": 1, "sides": ["ussr"] },
                      { "type": "hold_at_least_at_end", "cities": ["bravo-port"], "minimum": 1, "sides": ["axis"] }
                    ]
                    """,
                ),
            )

        assertEquals(
            listOf(VictoryGoals.EndGoal(listOf(axis), minimum = 1, cities = listOf(CityId("bravo-port")))),
            goals.endGoals,
        )
    }
}

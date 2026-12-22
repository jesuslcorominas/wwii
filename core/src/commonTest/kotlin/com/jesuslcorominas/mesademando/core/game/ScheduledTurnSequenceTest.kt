package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.setup.TestSetups
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * The turn sequence of a scenario: the order of turn of the rules, started in a later first turn and played
 * only by some sides. The test rules play axis then western allies in turn 1, by initiative in turn 2 and
 * western allies then axis from turn 3.
 */
class ScheduledTurnSequenceTest {
    private val config = TestRulesets.unitRolls().config
    private val axisFirst = listOf(Side.AXIS, Side.WESTERN_ALLIES)
    private val alliesFirst = listOf(Side.WESTERN_ALLIES, Side.AXIS)

    private fun sequence(
        firstTurn: Int = 1,
        sides: Set<Side>? = null,
    ) = ScheduledTurnSequence(
        config.turnOrder,
        StandardRuleset.PHASES,
        StandardRuleset.DEPLOYMENT,
        firstTurn = firstTurn,
        sides = sides,
    )

    @Test
    fun theDeploymentIsFollowedByTheFirstTurnOfTheScenario() {
        val walked = sequence(firstTurn = 3).walk(lastTurn = 4)

        assertEquals(listOf(0, 3, 4), walked.map { it.position.turn }.distinct())
        assertEquals(
            TurnStep.NewTurn(3),
            sequence(firstTurn = 3).next(
                TurnPosition(0, Side.AXIS, StandardRuleset.DEPLOYMENT),
                alliesFirst,
                lastTurn = 4,
            ),
        )
    }

    @Test
    fun theTurnsBeforeTheFirstOneAreOutOfRange() {
        val scenario = sequence(firstTurn = 3)
        for (turn in 1..2) {
            val issue = scenario.check(TurnPosition(turn, Side.AXIS, StandardRuleset.MOVEMENT), axisFirst, lastTurn = 4)
            assertEquals(PositionIssue.TurnOutOfRange(turn, 4, 3), issue)
            assertEquals("Turn $turn is outside 0 and 3..4", issue?.message)
        }
        assertNull(scenario.check(TurnPosition(3, Side.AXIS, StandardRuleset.MOVEMENT), alliesFirst, lastTurn = 4))
        assertEquals(
            "Turn 5 is outside 0..4",
            PositionIssue.TurnOutOfRange(5, 4).message,
        )
    }

    @Test
    fun theDeploymentFollowsTheOrderOfTheFirstTurn() {
        assertEquals(alliesFirst, sequence(firstTurn = 3).first().order)
        assertEquals(axisFirst, sequence().first().order)
    }

    @Test
    fun onlyTheSidesThatPlayTakeTurns() {
        val walked = sequence(sides = setOf(Side.WESTERN_ALLIES)).walk(lastTurn = 4)

        val orders = walked.ordersByTurn()
        assertEquals((0..4).associateWith { listOf(Side.WESTERN_ALLIES) }, orders)
    }

    @Test
    fun onlyTheSidesThatPlayRollForInitiative() {
        val dice = Dice(RngState.seeded(7))
        val start = sequence(sides = setOf(Side.AXIS)).startTurn(2, listOf(Side.AXIS), dice)

        assertEquals(listOf(Side.AXIS), start.order)
        assertEquals(listOf(Side.AXIS), start.initiative.map { it.side })
        assertEquals(1, dice.rolls.size)
    }

    @Test
    fun aRuleWithoutAnySideThatPlaysIsRefused() {
        assertFailsWith<IllegalArgumentException> { sequence(sides = setOf(Side.USSR)) }
        assertFailsWith<IllegalArgumentException> { sequence(firstTurn = 0) }
    }

    @Test
    fun theCampaignKeepsTheSequenceOfTheRules() {
        val ruleset = StandardRuleset(config)

        assertSame(ruleset.turnSequence, ruleset.turnSequenceFor(TestSetups.valid(), TestCatalogs.valid()))
    }

    @Test
    fun aScenarioGetsItsFirstTurnAndTheSidesOfItsActiveNations() {
        val catalog = TestCatalogs.valid()
        val setup =
            SetupJson.decode(
                """
                {
                  "formatVersion": 2, "id": "test-scenario", "name": "Test scenario", "catalog": "test-small",
                  "firstTurn": 2, "lastTurn": 4, "nations": ["AA"],
                  "deployment": [ { "nation": "AA", "territory": "AA", "land": 1 } ],
                  "reinforcements": [], "specials": []
                }
                """,
                catalog,
            )

        val scenario = assertIs<ScheduledTurnSequence>(StandardRuleset(config).turnSequenceFor(setup, catalog))

        assertEquals(2, scenario.firstTurn)
        assertEquals(setOf(Side.AXIS), scenario.sides)
    }
}

package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.catalog.TestCatalogs
import com.jesuslcorominas.wwii.core.map.TestMaps
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.DelayedEntry
import com.jesuslcorominas.wwii.core.ruleset.InitiativeTieBreak
import com.jesuslcorominas.wwii.core.ruleset.RuleBlock
import com.jesuslcorominas.wwii.core.ruleset.TestRulesets
import com.jesuslcorominas.wwii.core.ruleset.TurnOrder
import com.jesuslcorominas.wwii.core.ruleset.TurnOrderRule
import com.jesuslcorominas.wwii.core.ruleset.TurnOrderSegment
import com.jesuslcorominas.wwii.core.ruleset.WarEntryRules
import com.jesuslcorominas.wwii.core.setup.TestSetups
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What [StandardRuleset] already does with its config, checked for each test preset. */
class StandardRulesetTest {
    private val axisFirst = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES)
    private val ussrFirst = listOf(Side.USSR, Side.WESTERN_ALLIES, Side.AXIS)

    /** Order of sides in each turn of a 4-turn campaign (the test setup), turn 0 being the deployment. */
    private val expectedOrders =
        mapOf(
            "test-scaled" to (0..4).associateWith { axisFirst },
            // Turn 2 is an initiative turn: until #9 rolls for it, it keeps the reference order.
            "test-unit-rolls" to (0..4).associateWith { if (it >= 3) ussrFirst else axisFirst },
        )

    @Test
    fun everyPresetIsTheSameRulesetWithDifferentValues() {
        val ids = TestRulesets.all().map { StandardRuleset(it.config).id }.distinct()

        assertEquals(listOf(StandardRuleset.ID), ids)
    }

    @Test
    fun theTurnSequenceFollowsTheTurnOrderOfEachPreset() {
        for (preset in TestRulesets.all()) {
            val played = walk(StandardRuleset(preset.config).turnSequence, lastTurn = 4)

            assertEquals(expectedOrders.getValue(preset.id), played, preset.id)
        }
    }

    @Test
    fun everySideOfATurnPlaysEveryPhaseUntilTheLastSideOfTheLastTurn() {
        val lastSide = mapOf("test-scaled" to Side.WESTERN_ALLIES, "test-unit-rolls" to Side.AXIS)
        for (preset in TestRulesets.all()) {
            val sequence = StandardRuleset(preset.config).turnSequence
            val first = sequence.first()
            assertEquals(TurnPosition(0, Side.AXIS, StandardRuleset.DEPLOYMENT), first, preset.id)
            val positions = generateSequence(first) { sequence.next(it, 4) }.toList()

            assertEquals(3 + 4 * 3 * StandardRuleset.PHASES.size, positions.size, preset.id)
            assertEquals(TurnPosition(4, lastSide.getValue(preset.id), StandardRuleset.COMBAT), positions.last())
            assertNull(sequence.next(positions.last(), 4), preset.id)
        }
    }

    @Test
    fun aSideOutsideTheOrderOfItsTurnIsAnError() {
        val order = TurnOrder(listOf(TurnOrderSegment(1, TurnOrderRule.Fixed(listOf(Side.AXIS)))))
        val sequence = ScheduledTurnSequence(order, StandardRuleset.PHASES, StandardRuleset.DEPLOYMENT)

        assertFailsWith<IllegalArgumentException> {
            sequence.next(TurnPosition(1, Side.USSR, StandardRuleset.MOVEMENT), 4)
        }
    }

    @Test
    fun aScheduledSequenceChecksItsPhases() {
        val order = TestRulesets.scaled().config.turnOrder
        val deployment = StandardRuleset.DEPLOYMENT
        assertFailsWith<IllegalArgumentException> { ScheduledTurnSequence(order, emptyList(), deployment) }
        assertFailsWith<IllegalArgumentException> {
            ScheduledTurnSequence(order, listOf(StandardRuleset.MOVEMENT, StandardRuleset.MOVEMENT), deployment)
        }
        assertFailsWith<IllegalArgumentException> { ScheduledTurnSequence(order, listOf(deployment), deployment) }
        assertNull(
            ScheduledTurnSequence(
                order,
                StandardRuleset.PHASES,
                deployment,
            ).next(TurnPosition(0, Side.WESTERN_ALLIES, deployment), 0),
        )
    }

    @Test
    fun anInitiativeSegmentKeepsItsReferenceOrderForNow() {
        val order =
            TurnOrder(
                listOf(
                    TurnOrderSegment(1, TurnOrderRule.Fixed(listOf(Side.AXIS, Side.USSR))),
                    TurnOrderSegment(
                        2,
                        TurnOrderRule.Initiative(
                            listOf(Side.USSR, Side.AXIS),
                            InitiativeTieBreak.REVERSE_PREVIOUS_ORDER,
                        ),
                    ),
                ),
            )
        val sequence = ScheduledTurnSequence(order, listOf(StandardRuleset.MOVEMENT), StandardRuleset.DEPLOYMENT)

        assertEquals(
            mapOf(
                0 to listOf(Side.AXIS, Side.USSR),
                1 to listOf(Side.AXIS, Side.USSR),
                2 to listOf(Side.USSR, Side.AXIS),
            ),
            walk(sequence, lastTurn = 2),
        )
    }

    @Test
    fun aTurnOrderBlockTakenFromTheOtherPresetChangesTheSequence() {
        val mixed = TestRulesets.scaled().build(mapOf(RuleBlock.TURN_ORDER to TestRulesets.unitRolls()))

        assertEquals(
            expectedOrders.getValue("test-unit-rolls"),
            walk(StandardRuleset(mixed).turnSequence, lastTurn = 4),
        )
    }

    @Test
    fun nationsWithADelayedEntryStartOutOfTheWar() {
        for (preset in TestRulesets.all()) {
            val start = TestGames.engine(StandardRuleset(preset.config)).start(seed = 1)

            assertEquals(setOf(NationId("BB")), start.nations.filterValues { it.atWar }.keys, preset.id)
        }
    }

    @Test
    fun withoutDelayedEntriesTheDefaultDecides() {
        for (preset in TestRulesets.all()) {
            val config = preset.config.copy(warEntry = WarEntryRules(emptyList()))
            val start = TestGames.engine(StandardRuleset(config)).start(seed = 1)

            assertEquals(setOf(NationId("AA"), NationId("BB")), start.nations.filterValues { it.atWar }.keys)
        }
    }

    @Test
    fun rulesThatDoNotFitTheDataAreAConfigurationError() {
        val config =
            TestRulesets.scaled().config.copy(
                warEntry = WarEntryRules(listOf(DelayedEntry(NationId("SUN"), 5, unlessAttacked = true))),
            )

        val error =
            assertFailsWith<IllegalArgumentException> {
                GameContext(TestMaps.valid(), TestCatalogs.valid(), TestSetups.valid(), StandardRuleset(config))
            }
        assertTrue("unknown nation SUN" in error.message.orEmpty(), error.message)
    }

    @Test
    fun theEngineSavesTheConfigAndStillRejectsUnsupportedActions() {
        for (preset in TestRulesets.all()) {
            val engine = TestGames.engine(StandardRuleset(preset.config))
            val start = engine.start(seed = 3)
            assertEquals(preset.config, start.rules, preset.id)

            val place = GameAction.PlaceCounter(Side.AXIS, TestGames.AA_L1, TestGames.ALFA_CITY)
            assertEquals(
                ActionResult.Rejected(EngineRejection.NotSupported(place, StandardRuleset.ID)),
                engine.apply(start, place),
            )
            val ended = engine.apply(start, GameAction.EndPhase(Side.AXIS)) as ActionResult.Applied
            assertEquals(TurnPosition(0, Side.USSR, StandardRuleset.DEPLOYMENT), ended.state.position, preset.id)
        }
    }

    private fun walk(
        sequence: TurnSequence,
        lastTurn: Int,
    ): Map<Int, List<Side>> =
        generateSequence(sequence.first()) { sequence.next(it, lastTurn) }
            .groupBy({ it.turn }, { it.side })
            .mapValues { (_, sides) -> sides.distinct() }
}

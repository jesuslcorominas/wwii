package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.DelayedEntry
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeOrder
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeRoll
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeTieBreak
import com.jesuslcorominas.mesademando.core.ruleset.RuleBlock
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderSegment
import com.jesuslcorominas.mesademando.core.ruleset.WarEntryRules
import com.jesuslcorominas.mesademando.core.setup.TestSetups
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What [StandardRuleset] does with its config, checked for each test preset. */
class StandardRulesetTest {
    private val axisFirst = listOf(Side.AXIS, Side.WESTERN_ALLIES)
    private val alliesFirst = listOf(Side.WESTERN_ALLIES, Side.AXIS)
    private val phases = StandardRuleset.PHASES

    @Test
    fun everyPresetIsTheSameRulesetWithDifferentValues() {
        val ids = TestRulesets.all().map { StandardRuleset(it.config).id }.distinct()

        assertEquals(listOf(StandardRuleset.ID), ids)
    }

    @Test
    fun eachPhaseSaysWhichActionsItTakes() {
        val ruleset = StandardRuleset(TestRulesets.scaled().config)

        assertEquals(setOf(GameAction.PlaceCounter::class), ruleset.actionsIn(StandardRuleset.DEPLOYMENT))
        assertEquals(setOf(GameAction.PlaceCounter::class), ruleset.actionsIn(StandardRuleset.REINFORCEMENTS))
        assertEquals(
            setOf(GameAction.MoveCounter::class, GameAction.Embark::class, GameAction.Disembark::class),
            ruleset.actionsIn(StandardRuleset.MOVEMENT),
        )
        assertEquals(
            setOf(GameAction.DeclareCombat::class, GameAction.AdvanceAfterCombat::class),
            ruleset.actionsIn(StandardRuleset.COMBAT),
        )
        assertEquals(emptySet(), ruleset.actionsIn(StandardRuleset.END))
        // Every phase of the sequence is covered, and no kind of action is taken in two of them.
        val kinds = (phases + StandardRuleset.DEPLOYMENT).flatMap { ruleset.actionsIn(it) }
        assertEquals(kinds.size, kinds.toSet().size + 1) // PlaceCounter is in deployment and reinforcements.
    }

    @Test
    fun onlyTheEndPhaseClosesItself() {
        val ruleset = StandardRuleset(TestRulesets.all().first().config)

        assertEquals(listOf(StandardRuleset.END), (phases + StandardRuleset.DEPLOYMENT).filter(ruleset::closesItself))
    }

    @Test
    fun noPhaseClosesItselfByDefault() {
        assertEquals(emptyList(), (phases + StandardRuleset.DEPLOYMENT).filter(TestRuleset::closesItself))
    }

    @Test
    fun eachSidePlaysReinforcementsMovementCombatAndEnd() {
        assertEquals(
            listOf("reinforcements", "movement", "combat", "end"),
            phases.map { it.value },
        )
        val turnOne =
            StandardRuleset(TestRulesets.scaled().config)
                .turnSequence
                .walk(lastTurn = 4)
                .map { it.position }
                .filter { it.turn == 1 }
        assertEquals(axisFirst.flatMap { side -> phases.map { TurnPosition(1, side, it) } }, turnOne)
    }

    @Test
    fun aFixedOrderPlaysTheSameOrderEveryTurn() {
        val orders = StandardRuleset(TestRulesets.scaled().config).turnSequence.walk(lastTurn = 4).ordersByTurn()

        assertEquals((0..4).associateWith { axisFirst }, orders)
    }

    @Test
    fun theSegmentsOfThePresetDecideTheOrderOfEachTurn() {
        for (seed in 1L..20L) {
            val orders = StandardRuleset(TestRulesets.unitRolls().config).turnSequence.walk(4, seed).ordersByTurn()

            assertEquals(axisFirst, orders[0], "deployment, seed $seed")
            assertEquals(axisFirst, orders[1], "turn 1, seed $seed")
            assertEquals(axisFirst.toSet(), orders.getValue(2).toSet(), "initiative turn, seed $seed")
            assertEquals(alliesFirst, orders[3], "turn 3, seed $seed")
            assertEquals(alliesFirst, orders[4], "turn 4, seed $seed")
        }
    }

    @Test
    fun everySideOfATurnPlaysEveryPhaseUntilTheLastSideOfTheLastTurn() {
        val lastSide = mapOf("test-scaled" to Side.WESTERN_ALLIES, "test-unit-rolls" to Side.AXIS)
        for (preset in TestRulesets.all()) {
            val sequence = StandardRuleset(preset.config).turnSequence
            assertEquals(TurnStart(TurnPosition(0, Side.AXIS, StandardRuleset.DEPLOYMENT), axisFirst), sequence.first())
            val walked = sequence.walk(lastTurn = 4)
            val last = walked.last()

            assertEquals(2 + 4 * 2 * phases.size, walked.size, preset.id)
            assertEquals(TurnPosition(4, lastSide.getValue(preset.id), StandardRuleset.END), last.position, preset.id)
            assertEquals(TurnStep.CampaignOver, sequence.next(last.position, last.order, 4), preset.id)
        }
    }

    @Test
    fun anInitiativeTurnRollsOneDiePerSideInTheReferenceOrder() {
        val sequence = StandardRuleset(TestRulesets.unitRolls().config).turnSequence
        for (seed in 1L..20L) {
            val dice = Dice(RngState.seeded(seed))
            val same = Dice(RngState.seeded(seed))

            val start = sequence.startTurn(2, axisFirst, dice)

            val expectedRolls = axisFirst.map { InitiativeRoll(it, same.roll(6)) }
            val expectedOrder =
                InitiativeOrder.resolve(expectedRolls, axisFirst, InitiativeTieBreak.REVERSE_PREVIOUS_ORDER)
            assertEquals(expectedRolls, start.initiative, "seed $seed")
            assertEquals(expectedOrder, start.order, "seed $seed")
            assertEquals(TurnPosition(2, expectedOrder.first(), phases.first()), start.position, "seed $seed")
            assertEquals(same.rolls, dice.rolls, "seed $seed")
        }
    }

    @Test
    fun aFixedTurnRollsNothing() {
        val sequence = StandardRuleset(TestRulesets.unitRolls().config).turnSequence
        val dice = Dice(RngState.seeded(7))

        val start = sequence.startTurn(3, axisFirst, dice)

        assertEquals(TurnStart(TurnPosition(3, Side.WESTERN_ALLIES, phases.first()), alliesFirst), start)
        assertEquals(emptyList(), dice.rolls)
    }

    @Test
    fun theDieOfTheRuleGivesTheInitiativeValues() {
        val faces = listOf(10, 20, 30)
        val order = initiativeOrder(listOf(Side.AXIS, Side.WESTERN_ALLIES), faces)
        val start =
            ScheduledTurnSequence(
                order,
                phases,
                StandardRuleset.DEPLOYMENT,
            ).startTurn(1, emptyList(), Dice(RngState.seeded(5)))

        assertTrue(start.initiative.all { it.value in faces }, "${start.initiative}")
    }

    @Test
    fun anInitiativeOrderIsAnyOrderOfItsSidesAFixedOneOnlyItsOwn() {
        val sequence = StandardRuleset(TestRulesets.unitRolls().config).turnSequence
        val position = { turn: Int, side: Side -> TurnPosition(turn, side, StandardRuleset.MOVEMENT) }

        assertNull(sequence.check(position(2, Side.WESTERN_ALLIES), alliesFirst, 4))
        assertNull(sequence.check(position(2, Side.AXIS), axisFirst, 4))
        assertEquals(
            PositionIssue.OrderDoesNotFitTurn(axisFirst, 3),
            sequence.check(position(3, Side.AXIS), axisFirst, 4),
        )
        assertEquals(
            PositionIssue.OrderDoesNotFitTurn(listOf(Side.AXIS), 2),
            sequence.check(position(2, Side.AXIS), listOf(Side.AXIS), 4),
        )
        assertNull(sequence.next(position(3, Side.AXIS), axisFirst, 4), "an order the turn does not admit")
        assertEquals(
            PositionIssue.OrderDoesNotFitTurn(alliesFirst, 0),
            sequence.check(TurnPosition(0, Side.AXIS, StandardRuleset.DEPLOYMENT), alliesFirst, 4),
        )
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
            ScheduledTurnSequence(order, phases, deployment)
                .next(TurnPosition(0, Side.WESTERN_ALLIES, deployment), axisFirst, 0),
        )
    }

    @Test
    fun theDeploymentUsesTheReferenceOrderOfAnInitiativeFirstTurn() {
        val sides = listOf(Side.USSR, Side.AXIS)
        val sequence = ScheduledTurnSequence(initiativeOrder(sides, DIE_FACES), phases, StandardRuleset.DEPLOYMENT)

        assertEquals(TurnStart(TurnPosition(0, Side.USSR, StandardRuleset.DEPLOYMENT), sides), sequence.first())
    }

    @Test
    fun aTurnOrderBlockTakenFromTheOtherPresetChangesTheSequence() {
        val mixed = TestRulesets.scaled().build(mapOf(RuleBlock.TURN_ORDER to TestRulesets.unitRolls()))

        assertEquals(
            StandardRuleset(TestRulesets.unitRolls().config).turnSequence.walk(4, seed = 9).ordersByTurn(),
            StandardRuleset(mixed).turnSequence.walk(4, seed = 9).ordersByTurn(),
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
    fun withoutADelayedEntryTheDefaultDecides() {
        for (preset in TestRulesets.all()) {
            // CC keeps its entry: a late entry nation needs one.
            val config = preset.config.copy(warEntry = WarEntryRules(listOf(DelayedEntry(NationId("CC"), 3, false))))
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
    fun theEngineSavesTheConfigAndPlacesTheDeployment() {
        for (preset in TestRulesets.all()) {
            val engine = TestGames.engine(StandardRuleset(preset.config))
            val start = engine.start(seed = 3)
            assertEquals(preset.config, start.rules, preset.id)

            val place = GameAction.PlaceCounter(Side.AXIS, TestGames.AA_L1, TestGames.ALFA_CITY)
            val placed = engine.apply(start, place) as ActionResult.Applied
            assertEquals(
                CounterLocation.OnMap(TestGames.ALFA_CITY),
                placed.state.locationOf(TestGames.AA_L1),
                preset.id,
            )
            assertIs<ActionResult.Rejected>(engine.apply(start, GameAction.EndPhase(Side.AXIS)), preset.id)

            val ended =
                engine.apply(
                    engine.withDeploymentPlaced(start),
                    GameAction.EndPhase(Side.AXIS),
                ) as ActionResult.Applied
            assertEquals(
                TurnPosition(0, Side.WESTERN_ALLIES, StandardRuleset.DEPLOYMENT),
                ended.state.position,
                preset.id,
            )
        }
    }

    private fun initiativeOrder(
        sides: List<Side>,
        faces: List<Int>,
    ) = TurnOrder(
        listOf(TurnOrderSegment(1, TurnOrderRule.Initiative(sides, InitiativeTieBreak.REVERSE_PREVIOUS_ORDER, faces))),
    )

    private companion object {
        val DIE_FACES = (1..6).toList()
    }
}

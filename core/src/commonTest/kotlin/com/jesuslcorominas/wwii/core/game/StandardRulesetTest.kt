package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.InitiativeTieBreak
import com.jesuslcorominas.wwii.core.ruleset.RuleBlock
import com.jesuslcorominas.wwii.core.ruleset.RulesPreset
import com.jesuslcorominas.wwii.core.ruleset.TurnOrder
import com.jesuslcorominas.wwii.core.ruleset.TurnOrderRule
import com.jesuslcorominas.wwii.core.ruleset.TurnOrderSegment
import com.jesuslcorominas.wwii.core.ruleset.WarEntryRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** What [StandardRuleset] already does with its config, checked for every preset. */
class StandardRulesetTest {
    private val axisFirst = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES)
    private val ussrFirst = listOf(Side.USSR, Side.WESTERN_ALLIES, Side.AXIS)

    /** Order of sides in each turn of an 18-turn campaign, turn 0 being the deployment. */
    private val expectedOrders =
        mapOf(
            RulesPreset.CLASSIC to (0..18).associateWith { axisFirst },
            // Turns 8 to 12 are initiative turns: until #9 rolls for it, they keep the reference order.
            RulesPreset.ADVANCED to (0..18).associateWith { if (it >= 13) ussrFirst else axisFirst },
        )

    @Test
    fun bothPresetsAreTheSameRulesetWithDifferentValues() {
        val classic = StandardRuleset(RulesPreset.CLASSIC.config)
        val advanced = StandardRuleset(RulesPreset.ADVANCED.config)

        assertEquals(classic.id, advanced.id)
        assertEquals(StandardRuleset.ID, classic.id)
    }

    @Test
    fun theTurnSequenceFollowsTheTurnOrderOfEachPreset() {
        for ((preset, orders) in expectedOrders) {
            val sequence = StandardRuleset(preset.config).turnSequence
            val played = walk(sequence, lastTurn = 18)

            assertEquals(orders, played, "$preset")
        }
    }

    @Test
    fun everySideOfATurnPlaysEveryPhaseUntilTheLastSideOfTheLastTurn() {
        val lastSide = mapOf(RulesPreset.CLASSIC to Side.WESTERN_ALLIES, RulesPreset.ADVANCED to Side.AXIS)
        for ((preset, side) in lastSide) {
            val sequence = StandardRuleset(preset.config).turnSequence
            val first = sequence.first()
            assertEquals(TurnPosition(0, Side.AXIS, StandardRuleset.DEPLOYMENT), first, "$preset")
            val positions = generateSequence(first) { sequence.next(it, 18) }.toList()

            assertEquals(3 + 18 * 3 * StandardRuleset.PHASES.size, positions.size, "$preset")
            assertEquals(TurnPosition(18, side, StandardRuleset.COMBAT), positions.last(), "$preset")
            assertNull(sequence.next(positions.last(), 18), "$preset")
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
        val classicWithAdvancedOrder =
            RulesPreset.build(RulesPreset.CLASSIC, mapOf(RuleBlock.TURN_ORDER to RulesPreset.ADVANCED))

        assertEquals(
            expectedOrders.getValue(RulesPreset.ADVANCED),
            walk(StandardRuleset(classicWithAdvancedOrder).turnSequence, lastTurn = 18),
        )
    }

    @Test
    fun nationsWithADelayedEntryStartOutOfTheWar() {
        for (preset in RulesPreset.entries) {
            // The presets delay the USSR, which the test catalog lacks: the same entry rule goes on nation AA.
            val entry =
                preset.config.warEntry.delayed
                    .single()
            val config = preset.config.copy(warEntry = WarEntryRules(listOf(entry.copy(nation = NationId("AA")))))
            val start = TestGames.engine(StandardRuleset(config)).start(seed = 1)

            val atWar = start.nations.filterValues { it.atWar }.keys
            assertEquals(setOf(NationId("BB")), atWar, "$preset")
        }
    }

    @Test
    fun withoutDelayedEntriesTheDefaultDecides() {
        for (preset in RulesPreset.entries) {
            val config = preset.config.copy(warEntry = WarEntryRules(emptyList()))
            val start = TestGames.engine(StandardRuleset(config)).start(seed = 1)

            assertEquals(setOf(NationId("AA"), NationId("BB")), start.nations.filterValues { it.atWar }.keys)
        }
    }

    @Test
    fun theEngineSavesTheConfigAndStillRejectsUnsupportedActions() {
        for (preset in RulesPreset.entries) {
            val ruleset = StandardRuleset(preset.config)
            val engine = TestGames.engine(ruleset)
            val start = engine.start(seed = 3)
            assertEquals(preset.config, start.rules, "$preset")

            val place = GameAction.PlaceCounter(Side.AXIS, TestGames.AA_L1, TestGames.ALFA_CITY)
            assertEquals(
                ActionResult.Rejected(EngineRejection.NotSupported(place, StandardRuleset.ID)),
                engine.apply(start, place),
            )
            val ended = engine.apply(start, GameAction.EndPhase(Side.AXIS)) as ActionResult.Applied
            assertEquals(TurnPosition(0, Side.USSR, StandardRuleset.DEPLOYMENT), ended.state.position, "$preset")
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

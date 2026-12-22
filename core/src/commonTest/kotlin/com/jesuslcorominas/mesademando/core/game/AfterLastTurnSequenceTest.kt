package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeTieBreak
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderSegment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** What the turn sequence does after the last turn of the campaign, stopping there or going on. */
class AfterLastTurnSequenceTest {
    private val axisFirst = listOf(Side.AXIS, Side.WESTERN_ALLIES)
    private val alliesFirst = listOf(Side.WESTERN_ALLIES, Side.AXIS)
    private val phases = StandardRuleset.PHASES
    private val lastTurn = 4

    private val fixedLast = TurnOrder(listOf(TurnOrderSegment(1, TurnOrderRule.Fixed(alliesFirst))))
    private val initiativeLast =
        TurnOrder(
            listOf(
                TurnOrderSegment(1, TurnOrderRule.Fixed(axisFirst)),
                TurnOrderSegment(
                    3,
                    TurnOrderRule.Initiative(axisFirst, InitiativeTieBreak.REVERSE_PREVIOUS_ORDER, (1..6).toList()),
                ),
            ),
        )

    private fun sequence(
        order: TurnOrder,
        keepPlaying: Boolean,
    ) = ScheduledTurnSequence(order, phases, StandardRuleset.DEPLOYMENT, keepPlaying)

    private fun lastPhase(
        turn: Int,
        order: List<Side>,
    ) = TurnPosition(turn, order.last(), phases.last())

    @Test
    fun withoutKeepPlayingTheCampaignIsOverAfterTheLastTurn() {
        val sequence = sequence(fixedLast, keepPlaying = false)

        assertEquals(TurnStep.CampaignOver, sequence.next(lastPhase(lastTurn, alliesFirst), alliesFirst, lastTurn))
        assertIs<PositionIssue.TurnOutOfRange>(
            sequence.check(lastPhase(lastTurn + 1, alliesFirst), alliesFirst, lastTurn),
        )
    }

    @Test
    fun keepPlayingGoesOnWithoutLimitWithAFixedOrder() {
        val sequence = sequence(fixedLast, keepPlaying = true)
        val dice = Dice(RngState.seeded(1))

        for (turn in lastTurn..lastTurn + 20) {
            assertEquals(TurnStep.NewTurn(turn + 1), sequence.next(lastPhase(turn, alliesFirst), alliesFirst, lastTurn))
            val start = sequence.startTurn(turn + 1, alliesFirst, dice)
            assertEquals(alliesFirst, start.order)
            assertNull(sequence.check(start.position, start.order, lastTurn), "turn ${turn + 1}")
        }
        assertEquals(emptyList(), dice.rolls)
    }

    @Test
    fun keepPlayingRollsTheInitiativeOfTheLastSegmentInEveryExtraTurn() {
        val sequence = sequence(initiativeLast, keepPlaying = true)
        val dice = Dice(RngState.seeded(7))
        var order = axisFirst

        for (turn in lastTurn + 1..lastTurn + 10) {
            assertEquals(TurnStep.NewTurn(turn), sequence.next(lastPhase(turn - 1, order), order, lastTurn))
            val start = sequence.startTurn(turn, order, dice)
            assertEquals(axisFirst, start.initiative.map { it.side }, "turn $turn")
            assertNull(sequence.check(start.position, start.order, lastTurn), "turn $turn")
            order = start.order
        }
        assertEquals(20, dice.rolls.size)
    }

    @Test
    fun keepPlayingStillRejectsTurnsBeforeTheDeployment() {
        val sequence = sequence(fixedLast, keepPlaying = true)

        assertIs<PositionIssue.TurnOutOfRange>(
            sequence.check(TurnPosition(-1, Side.AXIS, phases.first()), alliesFirst, lastTurn),
        )
    }

    @Test
    fun turnsAfterTheLastOneHaveTheSamePhases() {
        val sequence = sequence(fixedLast, keepPlaying = true)

        assertEquals(phases, sequence.phasesOf(lastTurn + 5))
    }
}

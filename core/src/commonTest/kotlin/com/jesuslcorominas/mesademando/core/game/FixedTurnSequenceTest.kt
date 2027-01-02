package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FixedTurnSequenceTest {
    private val deploy = PhaseId("deployment")
    private val move = PhaseId("movement")
    private val fight = PhaseId("combat")
    private val order = listOf(Side.AXIS, Side.USSR)
    private val sequence = FixedTurnSequence(order, listOf(move, fight), deploy)

    @Test
    fun startsWithTheDeploymentOfTheFirstSide() {
        assertEquals(TurnStart(TurnPosition(0, Side.AXIS, deploy), order), sequence.first())
    }

    @Test
    fun theDeploymentTurnHasOnlyTheDeploymentPhaseAndTheOthersEveryPhase() {
        assertEquals(listOf(deploy), sequence.phasesOf(0))
        assertEquals(listOf(move, fight), sequence.phasesOf(1))
        assertEquals(listOf(move, fight), sequence.phasesOf(7))
    }

    @Test
    fun everyPositionOfTheWalkIsAPhaseOfItsTurn() {
        for (start in sequence.walk(lastTurn = 2)) {
            assertEquals(true, start.position.phase in sequence.phasesOf(start.position.turn), "${start.position}")
        }
    }

    @Test
    fun walksDeploymentThenEveryPhaseOfEverySideOfEveryTurn() {
        val positions = sequence.walk(lastTurn = 2).map { it.position }

        assertEquals(
            listOf(
                TurnPosition(0, Side.AXIS, deploy),
                TurnPosition(0, Side.USSR, deploy),
                TurnPosition(1, Side.AXIS, move),
                TurnPosition(1, Side.AXIS, fight),
                TurnPosition(1, Side.USSR, move),
                TurnPosition(1, Side.USSR, fight),
                TurnPosition(2, Side.AXIS, move),
                TurnPosition(2, Side.AXIS, fight),
                TurnPosition(2, Side.USSR, move),
                TurnPosition(2, Side.USSR, fight),
            ),
            positions,
        )
    }

    @Test
    fun theLastPhaseOfATurnStartsTheNextOne() {
        assertEquals(TurnStep.NewTurn(2), sequence.next(TurnPosition(1, Side.USSR, fight), order, lastTurn = 2))
        assertEquals(TurnStep.NewTurn(1), sequence.next(TurnPosition(0, Side.USSR, deploy), order, lastTurn = 2))
        assertEquals(
            TurnStart(TurnPosition(2, Side.AXIS, move), order),
            sequence.startTurn(2, order, Dice(RngState.seeded(1))),
        )
    }

    @Test
    fun nothingFollowsTheDeploymentOfACampaignWithoutTurns() {
        assertNull(sequence.next(TurnPosition(0, Side.USSR, deploy), order, lastTurn = 0))
    }

    @Test
    fun positionsOutsideTheSequenceAreReportedNotThrown() {
        val turnOne = TurnPosition(1, Side.AXIS, move)
        assertNull(sequence.check(turnOne, order, 2))
        assertEquals(
            PositionIssue.SideNotInOrder(Side.NEUTRAL, order),
            sequence.check(turnOne.copy(side = Side.NEUTRAL), order, 2),
        )
        assertEquals(PositionIssue.PhaseNotInTurn(deploy, 1), sequence.check(turnOne.copy(phase = deploy), order, 2))
        assertEquals(PositionIssue.PhaseNotInTurn(move, 0), sequence.check(turnOne.copy(turn = 0), order, 2))
        assertEquals(PositionIssue.TurnOutOfRange(-1, 2), sequence.check(turnOne.copy(turn = -1), order, 2))
        assertEquals(PositionIssue.TurnOutOfRange(3, 2), sequence.check(turnOne.copy(turn = 3), order, 2))
        assertEquals(
            PositionIssue.OrderDoesNotFitTurn(order.reversed(), 1),
            sequence.check(turnOne, order.reversed(), 2),
        )
        assertEquals(
            PositionIssue.OrderDoesNotFitTurn(listOf(Side.AXIS, Side.AXIS), 1),
            sequence.check(turnOne, listOf(Side.AXIS, Side.AXIS), 2),
        )

        // An unchecked position never throws: nothing follows it.
        assertNull(sequence.next(turnOne.copy(side = Side.NEUTRAL), order, 2))
        assertNull(sequence.next(turnOne.copy(phase = PhaseId("bogus")), order, 2))
        assertNull(sequence.next(TurnPosition(0, Side.AXIS, move), order, 2))
        assertNull(sequence.next(turnOne.copy(turn = 5), order, 2))
        assertNull(sequence.next(TurnPosition(-1, Side.USSR, fight), order, 2))
        assertNull(sequence.next(turnOne, order.reversed(), 2))
    }

    @Test
    fun rejectsEmptyOrRepeatedConfiguration() {
        assertFailsWith<IllegalArgumentException> { FixedTurnSequence(emptyList(), listOf(move), deploy) }
        assertFailsWith<IllegalArgumentException> { FixedTurnSequence(listOf(Side.AXIS), emptyList(), deploy) }
        assertFailsWith<IllegalArgumentException> {
            FixedTurnSequence(listOf(Side.AXIS, Side.AXIS), listOf(move), deploy)
        }
        assertFailsWith<IllegalArgumentException> { FixedTurnSequence(listOf(Side.AXIS), listOf(move, move), deploy) }
        assertFailsWith<IllegalArgumentException> { FixedTurnSequence(listOf(Side.AXIS), listOf(move, deploy), deploy) }
    }
}

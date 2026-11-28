package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FixedTurnSequenceTest {
    private val deploy = PhaseId("deployment")
    private val move = PhaseId("movement")
    private val fight = PhaseId("combat")
    private val sequence = FixedTurnSequence(listOf(Side.AXIS, Side.USSR), listOf(move, fight), deploy)

    @Test
    fun startsWithTheDeploymentOfTheFirstSide() {
        assertEquals(TurnPosition(0, Side.AXIS, deploy), sequence.first())
    }

    @Test
    fun walksDeploymentThenEveryPhaseOfEverySideOfEveryTurn() {
        val positions = generateSequence(sequence.first()) { sequence.next(it, lastTurn = 2) }.toList()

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
    fun nothingFollowsTheDeploymentOfACampaignWithoutTurns() {
        assertNull(sequence.next(TurnPosition(0, Side.USSR, deploy), lastTurn = 0))
    }

    @Test
    fun rejectsPositionsOutsideTheSequence() {
        assertFailsWith<IllegalArgumentException> { sequence.next(TurnPosition(1, Side.NEUTRAL, move), 2) }
        assertFailsWith<IllegalArgumentException> { sequence.next(TurnPosition(1, Side.AXIS, deploy), 2) }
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

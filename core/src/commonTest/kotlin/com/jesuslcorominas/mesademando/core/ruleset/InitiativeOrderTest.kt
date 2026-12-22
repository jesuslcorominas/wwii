package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.Side.AXIS
import com.jesuslcorominas.mesademando.core.nation.Side.USSR
import com.jesuslcorominas.mesademando.core.nation.Side.WESTERN_ALLIES
import kotlin.test.Test
import kotlin.test.assertEquals

/** Initiative rolls become the order of play, ties broken against the previous turn. */
class InitiativeOrderTest {
    private val previous = listOf(AXIS, USSR, WESTERN_ALLIES)

    private fun resolve(
        vararg rolls: Pair<Side, Int>,
        previousOrder: List<Side> = previous,
    ): List<Side> =
        InitiativeOrder.resolve(
            rolls.map { (side, value) -> InitiativeRoll(side, value) },
            previousOrder,
            InitiativeTieBreak.REVERSE_PREVIOUS_ORDER,
        )

    @Test
    fun theHighestRollPlaysFirst() {
        assertEquals(listOf(WESTERN_ALLIES, AXIS, USSR), resolve(AXIS to 4, USSR to 2, WESTERN_ALLIES to 6))
        assertEquals(listOf(USSR, WESTERN_ALLIES, AXIS), resolve(AXIS to 1, USSR to 6, WESTERN_ALLIES to 3))
    }

    @Test
    fun twoTiedSidesPlayInTheReverseOfTheirPreviousOrder() {
        // Axis played before the USSR last turn, so now the USSR goes first.
        assertEquals(listOf(USSR, AXIS, WESTERN_ALLIES), resolve(AXIS to 5, USSR to 5, WESTERN_ALLIES to 2))
        // The side that is not tied keeps its place by its roll.
        assertEquals(listOf(AXIS, WESTERN_ALLIES, USSR), resolve(AXIS to 6, USSR to 3, WESTERN_ALLIES to 3))
    }

    @Test
    fun threeTiedSidesPlayThePreviousOrderReversed() {
        assertEquals(previous.reversed(), resolve(AXIS to 4, USSR to 4, WESTERN_ALLIES to 4))
        val other = listOf(USSR, WESTERN_ALLIES, AXIS)
        assertEquals(
            other.reversed(),
            resolve(AXIS to 2, USSR to 2, WESTERN_ALLIES to 2, previousOrder = other),
        )
    }

    @Test
    fun theRollOrderDoesNotMatter() {
        assertEquals(
            resolve(AXIS to 5, USSR to 5, WESTERN_ALLIES to 1),
            resolve(WESTERN_ALLIES to 1, USSR to 5, AXIS to 5),
        )
    }

    @Test
    fun aTiedSideThatDidNotPlayBeforeGoesAfterTheOnesThatDid() {
        assertEquals(
            listOf(AXIS, USSR),
            resolve(USSR to 3, AXIS to 3, previousOrder = listOf(AXIS)),
        )
    }
}

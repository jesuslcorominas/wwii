package com.jesuslcorominas.mesademando.core.nation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SideTest {
    @Test
    fun belligerentSidesAreEveryoneButTheNeutrals() {
        assertEquals(listOf(Side.AXIS, Side.WESTERN_ALLIES, Side.USSR), BELLIGERENT_SIDES)
    }

    @Test
    fun westernAlliesAndUssrAreAllied() {
        assertTrue(Side.WESTERN_ALLIES.isAlliedWith(Side.USSR))
        assertTrue(Side.USSR.isAlliedWith(Side.WESTERN_ALLIES))
        assertTrue(Side.AXIS.isAlliedWith(Side.AXIS))
    }

    @Test
    fun axisIsAlliedWithNoOtherSide() {
        assertFalse(Side.AXIS.isAlliedWith(Side.WESTERN_ALLIES))
        assertFalse(Side.USSR.isAlliedWith(Side.AXIS))
    }

    @Test
    fun neutralsAreAlliedWithNobody() {
        assertFalse(Side.NEUTRAL.isAlliedWith(Side.NEUTRAL))
        assertFalse(Side.NEUTRAL.isAlliedWith(Side.AXIS))
        assertFalse(Side.WESTERN_ALLIES.isAlliedWith(Side.NEUTRAL))
    }
}

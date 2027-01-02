package com.jesuslcorominas.mesademando.ui.board.play

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DicePopupLayoutTest {
    // The room for the dice in a phone of 360 x 640 dp: the card, 12 dp in from the screen and with 20 dp of
    // padding, under the title and over the result and the foot.
    private val portraitWidth = 360f - 2 * 12 - 2 * 20
    private val portraitHeight = 380f

    // In 640 x 360 dp, the card at its 560 dp with 16 dp of padding, under the title and over the result.
    private val landscapeWidth = 560f - 2 * 16
    private val landscapeHeight = 150f

    private val label = 17f

    private fun portrait(
        attackers: Int,
        defenders: Int,
    ) = DicePopupLayout.dieSize(portraitWidth, portraitHeight, attackers, defenders, stacked = true, label = label)

    private fun landscape(
        attackers: Int,
        defenders: Int,
    ) = DicePopupLayout.dieSize(landscapeWidth, landscapeHeight, attackers, defenders, stacked = false, label = label)

    @Test
    fun threeAgainstTwoAreLargeInAPhoneInPortrait() {
        val size = portrait(3, 2)
        assertTrue(size in 80..DicePopupLayout.MAX_DP, "3 against 2 at $size dp")
        assertFits(size, portraitWidth, portraitHeight, 3, 2, stacked = true)
    }

    @Test
    fun eightAgainstEightAreSmallerButFitBothWays() {
        val portrait = portrait(8, 8)
        assertTrue(portrait < portrait(3, 2))
        assertTrue(portrait >= DicePopupLayout.MIN_DP)
        assertFits(portrait, portraitWidth, portraitHeight, 8, 8, stacked = true)
        val landscape = landscape(8, 8)
        assertTrue(landscape < landscape(3, 2))
        assertTrue(landscape >= DicePopupLayout.MIN_DP)
        assertFits(landscape, landscapeWidth, landscapeHeight, 8, 8, stacked = false)
    }

    @Test
    fun aSingleDieInAWideRoomStopsAtTheTop() {
        assertEquals(
            DicePopupLayout.MAX_DP,
            DicePopupLayout.dieSize(2000f, 2000f, 1, 1, stacked = false, label = label),
        )
    }

    @Test
    fun withNoRoomTheDiceKeepTheSmallestSize() {
        assertEquals(DicePopupLayout.MIN_DP, DicePopupLayout.dieSize(200f, 40f, 8, 8, stacked = true, label = label))
    }

    /** The size fits and one more dp does not: it is the largest. */
    private fun assertFits(
        size: Int,
        width: Float,
        height: Float,
        attackers: Int,
        defenders: Int,
        stacked: Boolean,
    ) {
        assertTrue(DicePopupLayout.fits(size, width, height, attackers, defenders, stacked, label))
        if (size < DicePopupLayout.MAX_DP) {
            assertFalse(DicePopupLayout.fits(size + 1, width, height, attackers, defenders, stacked, label))
        }
    }
}

package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The two warnings of the «next phase» button are turned off one at a time. */
class PendingWarningTest {
    @Test
    fun countersStillToPlaceAreWarnedAboutFirst() {
        assertEquals(PendingWarning.UNPLACED, PendingWarning.of(unplaced = 2))
        assertEquals(PendingWarning.UNMOVED, PendingWarning.of(unplaced = 0))
    }

    @Test
    fun notAskingAgainAboutReinforcementsKeepsTheWarningOfCountersNotMoved() {
        val settings = PendingWarning.UNPLACED.stopAsking(AppSettings())

        assertFalse(PendingWarning.UNPLACED.asks(settings))
        assertTrue(PendingWarning.UNMOVED.asks(settings))
    }

    @Test
    fun notAskingAgainAboutCountersNotMovedKeepsTheWarningOfReinforcements() {
        val settings = PendingWarning.UNMOVED.stopAsking(AppSettings())

        assertFalse(PendingWarning.UNMOVED.asks(settings))
        assertTrue(PendingWarning.UNPLACED.asks(settings))
    }
}

package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.ui.theme.AppColors
import kotlin.test.Test
import kotlin.test.assertNotEquals

/** The track of the objectives bars against the panel they sit on. */
class ObjectivesBarTest {
    @Test
    fun theTrackDoesNotBlendIntoThePanel() {
        // The panel under the board is the opaque `background` (the floating surface of the board style).
        assertNotEquals(AppColors["background"], BAR_TRACK)
    }
}

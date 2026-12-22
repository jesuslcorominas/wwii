package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.phase_confirm_text
import com.jesuslcorominas.mesademando.ui.resources.phase_confirm_unplaced
import com.jesuslcorominas.mesademando.ui.resources.phase_pending_unmoved
import com.jesuslcorominas.mesademando.ui.resources.phase_pending_unplaced
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import org.jetbrains.compose.resources.PluralStringResource

/**
 * What the «next phase» button warns about before closing the phase: reinforcements not placed (they are
 * lost) or counters that have not moved. Each one has its own setting, so «do not ask again» in one dialog
 * leaves the other warning on.
 */
enum class PendingWarning(
    /** What the button says is pending, under it. */
    val pendingText: PluralStringResource,
    /** What the dialog asks about. */
    val confirmText: PluralStringResource,
) {
    UNPLACED(Res.plurals.phase_pending_unplaced, Res.plurals.phase_confirm_unplaced),
    UNMOVED(Res.plurals.phase_pending_unmoved, Res.plurals.phase_confirm_text),
    ;

    /** Whether [settings] ask before closing a phase with this pending. */
    fun asks(settings: AppSettings): Boolean =
        when (this) {
            UNPLACED -> settings.confirmPhaseWithUnplaced
            UNMOVED -> settings.confirmPhaseWithPending
        }

    /** [settings] with this warning turned off and the other one as it was. */
    fun stopAsking(settings: AppSettings): AppSettings =
        when (this) {
            UNPLACED -> settings.copy(confirmPhaseWithUnplaced = false)
            UNMOVED -> settings.copy(confirmPhaseWithPending = false)
        }

    companion object {
        /** The warning for [unplaced] counters still to place: the unplaced ones go first. */
        fun of(unplaced: Int): PendingWarning = if (unplaced > 0) UNPLACED else UNMOVED
    }
}

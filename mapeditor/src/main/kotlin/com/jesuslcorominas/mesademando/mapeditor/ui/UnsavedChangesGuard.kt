package com.jesuslcorominas.mesademando.mapeditor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Asks before an action that would lose unsaved changes (closing, opening another map, starting a new
 * one). While [pending] is not null, the window shows the unsaved changes dialog.
 */
class UnsavedChangesGuard(
    private val hasUnsavedChanges: () -> Boolean,
) {
    var pending by mutableStateOf<(() -> Unit)?>(null)
        private set

    /** Runs [action] now if nothing would be lost; otherwise keeps it until the user answers. */
    fun request(action: () -> Unit) {
        if (hasUnsavedChanges()) pending = action else action()
    }

    /** Saves with [save] and runs the pending action only if the save worked. */
    fun saveAndContinue(save: () -> Boolean) {
        val action = pending ?: return
        pending = null
        if (save()) action()
    }

    /** Runs the pending action without saving. */
    fun discardAndContinue() {
        val action = pending ?: return
        pending = null
        action()
    }

    /** Forgets the pending action: nothing happens and the changes stay in the editor. */
    fun cancel() {
        pending = null
    }
}

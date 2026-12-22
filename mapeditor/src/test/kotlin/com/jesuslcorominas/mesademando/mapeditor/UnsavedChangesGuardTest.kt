package com.jesuslcorominas.mesademando.mapeditor

import com.jesuslcorominas.mesademando.mapeditor.ui.UnsavedChangesGuard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UnsavedChangesGuardTest {
    private var dirty = false
    private var runs = 0
    private val guard = UnsavedChangesGuard { dirty }
    private val action: () -> Unit = { runs++ }

    @Test
    fun withoutChangesTheActionRunsAtOnce() {
        guard.request(action)
        assertEquals(1, runs)
        assertNull(guard.pending)
    }

    @Test
    fun withChangesTheActionWaitsForAnAnswer() {
        dirty = true
        guard.request(action)
        assertEquals(0, runs)
        assertNotNull(guard.pending)
    }

    @Test
    fun savingRunsTheActionOnlyIfTheSaveWorked() {
        dirty = true
        guard.request(action)
        guard.saveAndContinue { false }
        assertEquals(0, runs)
        assertNull(guard.pending)

        guard.request(action)
        guard.saveAndContinue { true }
        assertEquals(1, runs)
        assertNull(guard.pending)
    }

    @Test
    fun discardingRunsTheActionWithoutSaving() {
        dirty = true
        var saved = false
        guard.request(action)
        guard.discardAndContinue()
        guard.saveAndContinue { true.also { saved = true } }
        assertEquals(1, runs)
        assertEquals(false, saved)
    }

    @Test
    fun cancellingForgetsTheAction() {
        dirty = true
        guard.request(action)
        guard.cancel()
        guard.discardAndContinue()
        assertEquals(0, runs)
        assertNull(guard.pending)
    }
}

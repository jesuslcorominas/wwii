package com.jesuslcorominas.wwii.ui

import com.jesuslcorominas.wwii.services.CrashReporter
import com.jesuslcorominas.wwii.ui.newgame.GameLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LoadLibraryTest {
    private class RecordingCrashReporter : CrashReporter {
        val errors = mutableListOf<Throwable>()

        override fun recordException(error: Throwable) {
            errors += error
        }

        override fun log(message: String) = Unit

        override fun setKey(
            key: String,
            value: String,
        ) = Unit
    }

    @Test
    fun aFailedLoadIsReportedAndGivesNoLibrary() {
        val reporter = RecordingCrashReporter()
        val failure = IllegalStateException("broken data")

        val library = runBlocking { loadLibrary(reporter) { throw failure } }

        assertNull(library)
        assertEquals(listOf<Throwable>(failure), reporter.errors)
    }

    @Test
    fun aLoadThatWorksReportsNothing() {
        val reporter = RecordingCrashReporter()
        val loaded = GameLibrary(emptyList())

        val library = runBlocking { loadLibrary(reporter) { loaded } }

        assertSame(loaded, library)
        assertTrue(reporter.errors.isEmpty())
    }

    @Test
    fun aCancelledLoadIsNotReported() {
        val reporter = RecordingCrashReporter()

        assertFailsWith<CancellationException> {
            runBlocking { loadLibrary(reporter) { throw CancellationException("left the screen") } }
        }
        assertTrue(reporter.errors.isEmpty())
    }
}

package com.jesuslcorominas.mesademando.ui

import com.jesuslcorominas.mesademando.services.CrashReporter
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialDefinition
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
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

        val library = runBlocking { loadOrReport(reporter) { throw failure } }

        assertNull(library)
        assertEquals(listOf<Throwable>(failure), reporter.errors)
    }

    @Test
    fun aLoadThatWorksReportsNothing() {
        val reporter = RecordingCrashReporter()
        val loaded = GameLibrary(emptyList())

        val library = runBlocking { loadOrReport(reporter) { loaded } }

        assertSame(loaded, library)
        assertTrue(reporter.errors.isEmpty())
    }

    @Test
    fun aTutorialThatCannotBeReadIsReportedAndLeavesTheLibrary() {
        val reporter = RecordingCrashReporter()
        val failure = IllegalStateException("missing file")

        val library = runBlocking { loadOrReport(reporter) { GameLibrary.of(TestData.documents()) } }
        val tutorial = runBlocking { loadOrReport<Tutorial>(reporter) { throw failure } }

        assertNull(tutorial)
        assertNotNull(library)
        assertEquals(listOf<Throwable>(failure), reporter.errors)
    }

    @Test
    fun aTutorialThatDoesNotFitTheDataIsReported() {
        val reporter = RecordingCrashReporter()
        val definition = TutorialDefinition.decode(TutorialFiles.real()).copy(setup = "no-such-setup")

        val library = runBlocking { loadOrReport(reporter) { GameLibrary.of(TestData.documents()) } }
        val tutorial = runBlocking { loadOrReport(reporter) { definition.resolve(library!!) } }

        assertNull(tutorial)
        assertEquals(1, reporter.errors.size)
    }

    @Test
    fun aCancelledLoadIsNotReported() {
        val reporter = RecordingCrashReporter()

        assertFailsWith<CancellationException> {
            runBlocking { loadOrReport(reporter) { throw CancellationException("left the screen") } }
        }
        assertTrue(reporter.errors.isEmpty())
    }
}

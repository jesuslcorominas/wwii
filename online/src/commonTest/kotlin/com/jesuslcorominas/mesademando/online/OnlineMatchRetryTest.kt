package com.jesuslcorominas.mesademando.online

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What is repeated without being asked, counted: every attempt spends quota. */
class OnlineMatchRetryTest {
    private suspend fun Desk.stuck(
        error: OnlineError,
        times: Int = 50,
    ): OnlineMatch {
        deployed()
        val match = ana.open()
        repeat(times) { ana.probe.submitErrors += error }
        play(match, listOf(script.endPhase()))
        return match
    }

    private fun Desk.comeAndGo(times: Int) =
        repeat(times) {
            ana.client.connected = false
            settle()
            ana.client.connected = true
            settle()
        }

    @Test
    fun `a failure alone repeats nothing however long it waits`() =
        desk {
            val match = stuck(OnlineError.NoConnection)

            pass(60 * 60_000L)

            assertEquals(1, ana.probe.submitted.size)
            assertTrue(OnlineNotice.PendingSubmission in match.notices)
        }

    @Test
    fun `it goes by itself when the connection comes back`() =
        desk {
            val match = stuck(OnlineError.NoConnection, times = 1)

            comeAndGo(1)

            assertEquals(2, ana.probe.submitted.size)
            assertEquals(4, table.game.last)
            assertEquals(emptySet(), match.notices)
        }

    @Test
    fun `a connection that comes and goes repeats it three times and then waits to be asked`() =
        desk {
            val match = stuck(OnlineError.NoConnection)

            comeAndGo(20)
            assertEquals(4, ana.probe.submitted.size)

            match.retry()
            settle()
            assertEquals(5, ana.probe.submitted.size)
        }

    @Test
    fun `the same game arriving again repeats nothing`() =
        desk {
            stuck(OnlineError.NoConnection)

            repeat(10) {
                ana.probe.injected.emit(OnlineResult.Success(table.game.copy(updatedAt = it.toLong())))
                settle()
            }

            assertEquals(1, ana.probe.submitted.size)
        }

    @Test
    fun `a submission that fails after another of the same play got in is not repeated either`() =
        runTest {
            val errors =
                listOf(
                    OnlineError.NoConnection,
                    OnlineError.QuotaExceeded,
                    OnlineError.NotSignedIn,
                    OnlineError.Unexpected("x"),
                )
            for (error in errors) {
                with(newDesk()) {
                    turnElsewhere()
                    val match = bea.open()
                    val first = script.restOfTurn()
                    script.play(*first.toTypedArray())
                    bea.probe.submitMillis = 100
                    match.play(match.board.actions + first + script.restOfTurn())
                    pass(150)
                    repeat(50) { bea.probe.submitErrors += error }
                    pass(60_000)

                    assertEquals(listOf(2, 3), bea.probe.submitted.map { it.number }, "$error")
                    assertTrue(OnlineNotice.PendingSubmission in match.notices, "$error")

                    bea.probe.submitErrors.clear()
                    match.retry()
                    pass(100)
                    assertEquals(3, table.game.last, "$error")
                }
            }
        }

    @Test
    fun `asking many times does not pile up and leaving waits only for what is being sent`() =
        desk {
            deployed()
            val match = ana.open()
            ana.probe.submitMillis = 10_000
            repeat(50) { ana.probe.submitErrors += OnlineError.NoConnection }
            match.play(match.board.actions + script.endPhase())
            repeat(10) { match.retry() }
            pass(10_000)
            assertEquals(1, ana.probe.submitted.size)

            // All at once, before the first one starts.
            repeat(10) { match.retry() }
            settle()
            repeat(10) { match.retry() }
            val leaving = scope.async(start = CoroutineStart.UNDISPATCHED) { match.abandon() }
            pass(10_000)

            assertTrue(leaving.isCompleted)
            assertEquals(OnlineResult.Success(Unit), leaving.await())
            assertEquals(2, ana.probe.submitted.size)
        }

    @Test
    fun `without quota or session the connection repeats nothing`() =
        desk {
            stuck(OnlineError.QuotaExceeded)

            comeAndGo(10)

            assertEquals(1, ana.probe.submitted.size)
        }

    @Test
    fun `a change in the server repeats it once`() =
        desk {
            stuck(OnlineError.Unexpected("x"))

            bea.client.repository.forgetName(table.id)
            settle()
            assertEquals(1, ana.probe.submitted.size)

            passDeadline()
            send(script.loseTurn(bea.me))
            assertEquals(2, ana.probe.submitted.size)
            comeAndGo(3)
            assertEquals(2, ana.probe.submitted.size)
        }

    @Test
    fun `a reading that fails is not repeated by itself either`() =
        desk {
            val match = bea.open()
            repeat(50) { bea.probe.readErrors += OnlineError.NoConnection }
            turnElsewhere()
            val before = bea.probe.readFrom.size

            pass(60_000)
            assertEquals(1, before)
            assertEquals(1, bea.probe.readFrom.size)
            bea.probe.readErrors.clear()
            match.retry()
            settle()

            assertEquals(2, bea.probe.readFrom.size)
            assertEquals(OnlineStatus.YourTurn, match.status)
        }

    @Test
    fun `a listening that ended is started again when asked and there is never more than one`() =
        desk {
            val errors =
                listOf(
                    OnlineError.QuotaExceeded to OnlineNotice.QuotaExceeded,
                    OnlineError.NotSignedIn to OnlineNotice.Failed(OnlineError.NotSignedIn),
                )
            errors.forEach { (error, _) -> ana.probe.listenErrors += error }
            val match = ana.open()
            for ((_, notice) in errors) {
                assertEquals(OnlineStatus.Loading, match.status)
                assertTrue(notice in match.notices, "${match.notices}")
                match.retry()
                settle()
            }

            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(emptySet(), match.notices)
            match.retry()
            settle()
            assertEquals(3, ana.probe.listened)
            assertEquals(1, ana.probe.mostListening)
            assertEquals(1, ana.probe.listening)
        }

    @Test
    fun `a room that is gone is listened to again when asked`() =
        desk {
            ana.probe.listenErrors += OnlineError.RoomNotFound
            val match = ana.open()
            assertEquals(OnlineStatus.RoomClosed, match.status)

            match.retry()
            settle()

            assertEquals(OnlineStatus.YourTurn, match.status)
        }

    @Test
    fun `opening it again listens again after ending the one before`() =
        desk {
            val app = ana.app()
            ana.probe.listenErrors += OnlineError.QuotaExceeded
            val first = app.match(table.id)
            settle()
            first.close()
            val second = app.match(table.id)
            settle()
            second.close()
            val third = app.match(table.id)
            settle()

            assertEquals(OnlineStatus.YourTurn, third.status)
            assertEquals(3, ana.probe.listened)
            assertEquals(1, ana.probe.mostListening)
            assertEquals(1, ana.probe.listening)
        }
}

package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.online.Next
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.SubmissionKind
import com.jesuslcorominas.mesademando.online.TestWorld.HALVES
import com.jesuslcorominas.mesademando.online.TestWorld.TWO
import com.jesuslcorominas.mesademando.online.memory.Table.Companion.HASH
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

/** The table «Repetir una operación» of docs/online.md: the answer is lost, and doing it again succeeds. */
class InMemoryRepeatTest {
    private val table = Table()

    /** [operation] gets in without this device knowing; again, later, it succeeds and writes nothing. */
    private suspend fun InMemoryClient.repeats(operation: suspend () -> OnlineResult<*>) {
        val before = table.server.data.value
        loseNextResponse()
        assertEquals<OnlineResult<*>>(refused(OnlineError.NoConnection), operation())
        val after = table.server.data.value
        assertNotEquals(before, after)
        table.now += MINUTE

        assertIs<OnlineResult.Success<*>>(operation())

        assertEquals(after, table.server.data.value)
    }

    @Test
    fun createJoinAndStart() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")

            ana.repeats { ana.repository.create(table.id, TWO, "Ana", HASH) }
            bea.repeats { bea.repository.join(table.id, "Bea", HALVES[1]) }
            ana.repeats { ana.repository.start(table.id, HALVES[0]) }

            // Also once the game has moved on, or the version is not enough any more.
            table.server.requiredCompat = 2
            assertEquals(DONE, bea.repository.join(table.id, "Bea", HALVES[1]))
            assertEquals(OnlineResult.Success(table.game), ana.repository.create(table.id, TWO, "Ana", HASH))
            ana.repository.abandon(table.id)
            assertEquals(DONE, ana.repository.start(table.id, HALVES[0]))
        }

    @Test
    fun leave() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            table.room(ana, bea)

            bea.repeats { bea.repository.leave(table.id) }

            // Somebody else has the seat, so the room cannot even be read; and then it is gone.
            carlos.repository.join(table.id, "Carlos", HALVES[2])
            assertEquals(DONE, bea.repository.leave(table.id))
            ana.repository.closeRoom(table.id)
            assertEquals(DONE, bea.repository.leave(table.id))
        }

    @Test
    fun closeRoom() =
        runTest {
            val ana = table.device("Ana")
            table.room(ana)

            ana.repeats { ana.repository.closeRoom(table.id) }
        }

    @Test
    fun submit() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            val play = ana.submission(1, Next.Same)
            val claim = bea.submission(2, Next.Turn(bea.me), SubmissionKind.LOST_TURN)

            ana.repeats { ana.repository.submit(table.id, play) }
            table.passDeadline()
            bea.repeats { bea.repository.submit(table.id, claim) }

            // Also after others, and with the game closed.
            assertEquals(DONE, ana.repository.submit(table.id, play))
            bea.repository.abandon(table.id)
            assertEquals(DONE, bea.repository.submit(table.id, claim))
        }

    @Test
    fun abandonAndInvalidate() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            ana.repository.submit(table.id, ana.submission(1, Next.Same))

            ana.repeats { ana.repository.abandon(table.id) }
            bea.repeats { bea.repository.invalidate(table.id, 1) }

            assertEquals(DONE, ana.repository.abandon(table.id))
            assertEquals(DONE, ana.repository.invalidate(table.id, 1))
            assertEquals(bea.me, table.game.closedBy)
        }

    @Test
    fun dismiss() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            for (n in 1..2) {
                table.passDeadline()
                bea.repository.submit(table.id, bea.submission(n, Next.Turn(ana.me), SubmissionKind.LOST_TURN))
            }

            bea.repeats { bea.repository.dismiss(table.id, ana.me) }
        }

    @Test
    fun voidOutdated() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            table.server.requiredCompat = 2

            ana.repeats { ana.repository.voidOutdated(table.id) }
            assertEquals(DONE, bea.repository.voidOutdated(table.id))
        }

    @Test
    fun forgetName() =
        runTest {
            val ana = table.device("Ana")
            table.started(ana, table.device("Bea"))

            ana.repeats { ana.repository.forgetName(table.id) }
        }
}

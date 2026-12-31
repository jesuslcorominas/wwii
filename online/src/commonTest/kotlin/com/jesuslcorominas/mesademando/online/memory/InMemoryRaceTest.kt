package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.online.Next
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.SubmissionKind
import com.jesuslcorominas.mesademando.online.TestWorld
import com.jesuslcorominas.mesademando.online.TestWorld.HALVES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals

/** Two devices that want the same: one gets it, and the other one is told so. */
class InMemoryRaceTest {
    @Test
    fun ofAPlayAndAClaimOnlyOneGetsIn() =
        runTest {
            for (claimFirst in listOf(true, false)) {
                val table = Table()
                val ana = table.device("Ana")
                val bea = table.device("Bea")
                table.started(ana, bea)
                table.passDeadline()
                val play = suspend { ana.repository.submit(table.id, ana.submission(1, Next.Same)) }
                val claim = suspend { bea.repository.submit(table.id, bea.claim()) }

                val results = if (claimFirst) listOf(claim(), play()) else listOf(play(), claim())

                val error = if (claimFirst) OnlineError.TurnClaimed else OnlineError.OutOfDate
                assertEquals<List<OnlineResult<*>>>(listOf(DONE, refused(error)), results)
                assertEquals(1, table.game.last)
            }
        }

    /** The same with real threads, where the platform has them. */
    @Test
    fun atTheSameTimeOnlyOneGetsIn() =
        runTest {
            withContext(Dispatchers.Default) {
                repeat(200) {
                    val table = Table()
                    val ana = table.device("Ana")
                    val bea = table.device("Bea")
                    table.started(ana, bea)
                    table.passDeadline()

                    val (play, claim) =
                        listOf(
                            async { ana.repository.submit(table.id, ana.submission(1, Next.Same)) },
                            async { bea.repository.submit(table.id, bea.claim()) },
                        ).awaitAll()

                    val playGotIn = play == DONE
                    assertEquals<OnlineResult<*>>(if (playGotIn) DONE else refused(OnlineError.TurnClaimed), play)
                    assertEquals<OnlineResult<*>>(if (playGotIn) refused(OnlineError.OutOfDate) else DONE, claim)
                    assertEquals(1, table.game.last)
                    val sent = table.server.data.value.submissions
                    assertEquals(1, sent.getValue(table.id).size)
                }
            }
        }

    @Test
    fun theLastSeatIsForOne() =
        runTest {
            withContext(Dispatchers.Default) {
                repeat(100) {
                    val table = Table()
                    table.room(table.device("Ana"))
                    val guests = List(4) { table.device("Guest $it") }

                    val results =
                        guests.map { async { it.repository.join(table.id, "Guest", HALVES[1]) } }.awaitAll()

                    assertEquals(1, results.count { it == DONE })
                    assertEquals(3, results.count { it == refused(OnlineError.RoomFull) })
                    assertEquals(2, table.game.seats.size)
                }
            }
        }

    private fun InMemoryClient.claim() =
        submission(1, Next.Turn(me), SubmissionKind.LOST_TURN, key = TestWorld.key(200))
}

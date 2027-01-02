package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.online.Next
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineGameState
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.SubmissionKind
import com.jesuslcorominas.mesademando.online.TestWorld.THREE
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The ways a game ends without the engine, and forgetting a name: what each writes and what is refused. */
class InMemoryCloseTest {
    private val table = Table()

    /** Ana lets [turns] turns go by, and Bea claims them. */
    private suspend fun missTurns(
        ana: InMemoryClient,
        bea: InMemoryClient,
        turns: Int,
    ) = repeat(turns) {
        table.passDeadline()
        val claim = bea.submission(table.game.last + 1, Next.Turn(ana.me), SubmissionKind.LOST_TURN)
        assertEquals(DONE, bea.repository.submit(table.id, claim))
    }

    @Test
    fun abandonSaysWhoLeftAndTouchesNothingElse() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val before = table.started(ana, bea)
            table.now += 5

            assertEquals(DONE, bea.repository.abandon(table.id))

            assertEquals(
                before.copy(
                    state = OnlineGameState.ABANDONED,
                    left = bea.me,
                    closedBy = bea.me,
                    updatedAt = table.now,
                ),
                table.game,
            )
        }

    @Test
    fun dismissNeedsEnoughMissedTurnsRunning() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            missTurns(ana, bea, turns = 1)

            table.assertRefused(OnlineError.OutOfDate) { bea.repository.dismiss(table.id, ana.me) }
            missTurns(ana, bea, turns = 1)
            table.assertRefused(OnlineError.Rejected) { ana.repository.dismiss(table.id, ana.me) }
            table.assertRefused(OnlineError.OutOfDate) { ana.repository.dismiss(table.id, bea.me) }
            val before = table.game
            table.now += 5

            assertEquals(DONE, bea.repository.dismiss(table.id, ana.me))

            assertEquals(
                before.copy(
                    state = OnlineGameState.ABANDONED,
                    left = ana.me,
                    closedBy = bea.me,
                    updatedAt = table.now,
                ),
                table.game,
            )
        }

    @Test
    fun whoComesBackAndClosesATurnIsNotDismissed() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            missTurns(ana, bea, turns = 2)
            ana.repository.submit(table.id, ana.submission(3, Next.Turn(bea.me)))

            table.assertRefused(OnlineError.OutOfDate) { bea.repository.dismiss(table.id, ana.me) }
        }

    @Test
    fun aGameIsVoidedOnlyWhenItsVersionIsBehind() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val before = table.started(ana, bea)

            table.assertRefused(OnlineError.Rejected) { ana.repository.voidOutdated(table.id) }
            table.server.requiredCompat = null
            table.assertRefused(OnlineError.Rejected) { ana.repository.voidOutdated(table.id) }
            table.server.requiredCompat = 2
            table.now += 5

            assertEquals(DONE, ana.repository.voidOutdated(table.id))

            assertEquals(
                before.copy(state = OnlineGameState.VOIDED, closedBy = ana.me, updatedAt = table.now),
                table.game,
            )
            table.assertRefused(OnlineError.GameClosed(OnlineGameState.VOIDED)) {
                bea.repository.invalidate(table.id, 1)
            }
        }

    @Test
    fun invalidatePointsAtASubmissionAndKeepsWhoLeft() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)

            table.assertRefused(OnlineError.Rejected) { bea.repository.invalidate(table.id, 1) }
            ana.repository.submit(table.id, ana.submission(1, Next.Same))
            for (number in listOf(0, 2)) {
                table.assertRefused(OnlineError.Rejected) { bea.repository.invalidate(table.id, number) }
            }
            ana.repository.abandon(table.id)
            val before = table.game
            table.now += 5

            assertEquals(DONE, bea.repository.invalidate(table.id, 1))

            assertEquals(
                before.copy(state = OnlineGameState.INVALID, closedBy = bea.me, about = 1, updatedAt = table.now),
                table.game,
            )
            assertEquals(ana.me, table.game.left)
        }

    @Test
    fun aGameInPlayOrFinishedCanBeInvalidated() =
        runTest {
            for (next in listOf(Next.Same, Next.Over)) {
                val table = Table()
                val ana = table.device("Ana")
                val bea = table.device("Bea")
                table.started(ana, bea)
                ana.repository.submit(table.id, ana.submission(1, next))

                assertEquals(DONE, bea.repository.invalidate(table.id, 1))

                assertEquals(OnlineGameState.INVALID, table.game.state)
            }
        }

    @Test
    fun aClosedGameTakesNothingElse() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            ana.repository.abandon(table.id)
            table.server.requiredCompat = 2
            val closed = OnlineError.GameClosed(OnlineGameState.ABANDONED)

            table.assertRefused(closed) { ana.repository.submit(table.id, ana.submission(1, Next.Same)) }
            table.assertRefused(closed) { bea.repository.abandon(table.id) }
            table.assertRefused(closed) { ana.repository.dismiss(table.id, bea.me) }
            table.assertRefused(closed) { bea.repository.voidOutdated(table.id) }
        }

    @Test
    fun forgetNameTouchesOnlyTheNameAndWorksInAnyState() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val room = table.room(ana, bea)
            table.now += 5

            assertEquals(DONE, bea.repository.forgetName(table.id))
            assertEquals(room.copy(names = room.names + (bea.me to null)), table.game)

            ana.repository.closeRoom(table.id)
            val before = table.started(ana, bea)
            ana.repository.abandon(table.id)
            val closed = table.game
            table.now += 5

            assertEquals(DONE, ana.repository.forgetName(table.id))
            assertEquals(closed.copy(names = before.names + (ana.me to null)), table.game)
        }

    @Test
    fun whoDoesNotPlayDoesNothing() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            val out = table.device("Out").repository
            table.started(ana, bea, carlos, setup = THREE)

            table.assertRefused(OnlineError.Rejected) { out.abandon(table.id) }
            table.assertRefused(OnlineError.Rejected) { out.dismiss(table.id, ana.me) }
            table.assertRefused(OnlineError.Rejected) { out.voidOutdated(table.id) }
            table.assertRefused(OnlineError.Rejected) { out.invalidate(table.id, 1) }
            table.assertRefused(OnlineError.Rejected) { out.forgetName(table.id) }
            table.assertRefused(OnlineError.Rejected) { out.closeRoom(table.id) }
        }

    @Test
    fun aGameThatDoesNotExistIsNotFound() =
        runTest {
            val ana = table.device("Ana")
            val none = Table.gameId(9)
            val operations: List<suspend () -> OnlineResult<*>> =
                listOf(
                    { ana.repository.abandon(none) },
                    { ana.repository.dismiss(none, ana.me) },
                    { ana.repository.voidOutdated(none) },
                    { ana.repository.invalidate(none, 1) },
                    { ana.repository.forgetName(none) },
                    { ana.repository.submissionsAfter(none, 0, 0) },
                )

            for (operation in operations) table.assertRefused(OnlineError.RoomNotFound, operation)
        }
}

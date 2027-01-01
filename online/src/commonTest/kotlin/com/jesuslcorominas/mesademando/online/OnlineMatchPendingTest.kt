package com.jesuslcorominas.mesademando.online

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What becomes of a submission that does not get in at the first go (docs/online.md, section 4). */
class OnlineMatchPendingTest {
    private val stuck = setOf(OnlineNotice.PendingSubmission, OnlineNotice.NoConnection)

    private fun discardedBy(error: OnlineError) = OnlineNotice.PlayDiscarded(DiscardReason.Refused(error))

    /** A match of Ana in turn 1, with the closing of a phase that did not get in because of [error]. */
    private suspend fun Desk.pending(error: OnlineError = OnlineError.NoConnection): OnlineMatch {
        deployed()
        val match = ana.open()
        ana.probe.submitErrors += error
        assertEquals(PlayOutcome.Committed, play(match, listOf(script.endPhase())))
        return match
    }

    @Test
    fun `without connection it waits and goes with the same key`() =
        desk {
            val match = pending()

            assertEquals(stuck, match.notices)
            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(refused(PlayRefusal.NotNow), match.play(match.board.actions + script.endPhase()))
            assertEquals(3, table.game.last)

            match.retry()
            settle()

            assertEquals(emptySet(), match.notices)
            assertEquals(4, table.game.last)
            assertEquals(
                1,
                ana.probe.submitted
                    .toSet()
                    .size,
            )
            assertEquals(2, ana.probe.submitted.size)
        }

    @Test
    fun `if it got in but the answer was lost it counts as sent`() =
        desk {
            deployed()
            val match = ana.open()
            ana.client.loseNextResponse()

            play(match, listOf(script.endPhase()))

            assertEquals(emptySet(), match.notices)
            assertEquals(4, table.game.last)
            assertEquals(4, match.board.submissions.size)
            assertEquals(PlayOutcome.Committed, play(match, listOf(script.endPhase())))
            assertEquals(5, table.game.last)
        }

    @Test
    fun `if the rival claimed the turn before it is lost and it says so`() =
        desk {
            val match = pending()
            passDeadline()

            send(script.loseTurn(bea.me))

            assertTrue(discardedBy(OnlineError.TurnClaimed) in match.notices, "${match.notices}")
            assertTrue(OnlineNotice.LostTurn(ana.me, 4, now()) in match.notices, "${match.notices}")
            assertEquals(script.state, match.board.state)
            assertEquals(OnlineStatus.RivalTurn(bea.me), match.status)
            assertEquals(SavedPlay.Nothing, LocalPlayStore(ana.store, ana.me, table.id).load())
        }

    @Test
    fun `a draft is lost too when the turn is claimed`() =
        desk {
            val match = ana.open()
            play(match, script.restOfTurn().take(1))
            passDeadline()

            send(script.loseTurn(bea.me))

            assertTrue(discardedBy(OnlineError.TurnClaimed) in match.notices, "${match.notices}")
            assertEquals(script.state, match.board.state)
        }

    @Test
    fun `a claim that arrives after a play is dropped and can be made again`() =
        desk {
            deployed()
            val match = bea.open()
            passDeadline()
            bea.probe.submitErrors += OnlineError.NoConnection
            assertEquals(PlayOutcome.Committed, match.claim())
            settle()

            send(script.play(script.endPhase()))

            assertTrue(discardedBy(OnlineError.OutOfDate) in match.notices, "${match.notices}")
            assertTrue(OnlineNotice.RivalPastDeadline(ana.me) in match.notices, "${match.notices}")
            assertEquals(PlayOutcome.Committed, match.claim())
            settle()
            assertEquals(5, table.game.last)
            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(listOf(4, 4, 5), bea.probe.submitted.map { it.number })
        }

    @Test
    fun `what was played from another device wins`() =
        desk {
            val match = pending()

            send(script.playTurn())

            assertTrue(discardedBy(OnlineError.OutOfDate) in match.notices, "${match.notices}")
            assertEquals(script.state, match.board.state)
        }

    @Test
    fun `it is dropped if the game was closed`() =
        desk {
            val match = pending()

            bea.client.repository.abandon(table.id)
            settle()

            assertEquals(OnlineStatus.Left(bea.me, closedLegalGame = false), match.status)
            assertEquals(
                setOf<OnlineNotice>(discardedBy(OnlineError.GameClosed(OnlineGameState.ABANDONED))),
                match.notices,
            )
            assertEquals(1, ana.probe.submitted.size)
        }

    @Test
    fun `some errors keep it`() =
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
                    val match = pending(error)
                    assertTrue(OnlineNotice.PendingSubmission in match.notices, "$error: ${match.notices}")
                    assertEquals(2, match.notices.size, "$error: ${match.notices}")
                    match.retry()
                    settle()
                    assertEquals(4, table.game.last, "$error")
                }
            }
        }

    @Test
    fun `the rest drop it and the same can be played again`() =
        runTest {
            val errors =
                listOf(
                    OnlineError.TurnClaimed,
                    OnlineError.OutOfDate,
                    OnlineError.NotYourTurn,
                    OnlineError.Rejected,
                    OnlineError.GameClosed(OnlineGameState.ABANDONED),
                )
            for (error in errors) {
                with(newDesk()) {
                    val match = pending(error)
                    assertEquals(setOf<OnlineNotice>(discardedBy(error)), match.notices, "$error")
                    assertEquals(script.state, match.board.state, "$error")
                    assertEquals(1, ana.probe.submitted.size, "$error")
                    assertEquals(PlayOutcome.Committed, play(match, listOf(script.endPhase())), "$error")
                    assertEquals(emptySet(), match.notices, "$error")
                }
            }
        }

    @Test
    fun `if the first of several is dropped the rest go with it`() =
        desk {
            turnElsewhere()
            val match = bea.open()
            val first = script.restOfTurn()
            val before = match.board.state
            script.play(*first.toTypedArray())
            bea.probe.submitErrors += OnlineError.Rejected

            play(match, first + script.restOfTurn())

            assertEquals(1, bea.probe.submitted.size)
            assertEquals(1, table.game.last)
            assertEquals(before, match.board.state)
        }

    @Test
    fun `a claim before time is refused by the server and said`() =
        desk {
            val match = bea.open()

            assertEquals(PlayOutcome.Committed, match.claim())
            settle()

            assertEquals(setOf<OnlineNotice>(discardedBy(OnlineError.DeadlineNotOver)), match.notices)
            assertEquals(0, table.game.last)
        }

    @Test
    fun `nothing is played with data of the cache nor with submissions missing`() =
        desk {
            val mine = ana.open()
            val theirs = bea.open()
            ana.client.connected = false
            bea.client.connected = false
            settle()

            assertEquals(refused(PlayRefusal.NotNow), play(mine, script.restOfTurn()))
            assertEquals(refused(PlayRefusal.NotNow), theirs.claim())

            ana.client.connected = true
            bea.client.connected = true
            settle()
            bea.probe.readErrors += OnlineError.NoConnection
            turnElsewhere()

            assertEquals(OnlineStatus.Loading, theirs.status)
            assertTrue(OnlineNotice.NoConnection in theirs.notices)
            assertEquals(refused(PlayRefusal.NotNow), theirs.play(theirs.board.actions))
            assertEquals(emptyList(), ana.probe.submitted + bea.probe.submitted)
        }

    @Test
    fun `while it is being sent nothing else is taken and the answer does not wait`() =
        desk {
            deployed()
            val match = ana.open()
            ana.probe.submitMillis = 10_000
            match.play(match.board.actions + script.endPhase())
            val began = now()

            assertEquals(refused(PlayRefusal.NotNow), match.play(match.board.actions + script.endPhase()))

            assertEquals(began, now())
            pass(10_000)
            assertEquals(1, ana.probe.submitted.size)
        }

    @Test
    fun `a game read before the submission got in does not take it back`() =
        desk {
            val match = ana.open()
            val old = table.game
            ana.probe.submitMillis = 1_000
            match.play(script.restOfTurn())
            // It arrives while it is being sent, and again afterwards.
            ana.probe.injected.emit(OnlineResult.Success(old))
            pass(1_000)
            val after = match.state.value
            ana.probe.injected.emit(OnlineResult.Success(old))
            settle()

            assertEquals(OnlineStatus.RivalTurn(bea.me), after.status)
            assertEquals(OnlineStatus.RivalTurn(bea.me), match.status)
            assertEquals(
                1,
                match.state.value.game
                    ?.last,
            )
            assertEquals(after.deadlineAt, match.state.value.deadlineAt)
            assertEquals(emptySet(), match.notices)
            assertEquals(refused(PlayRefusal.NotNow), match.play(match.board.actions + script.restOfTurn()))
        }
}

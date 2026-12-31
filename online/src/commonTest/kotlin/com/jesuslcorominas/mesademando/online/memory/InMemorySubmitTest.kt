package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.online.Next
import com.jesuslcorominas.mesademando.online.OnlineError
import com.jesuslcorominas.mesademando.online.OnlineGameState
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.Script
import com.jesuslcorominas.mesademando.online.Submission
import com.jesuslcorominas.mesademando.online.SubmissionKind
import com.jesuslcorominas.mesademando.online.TestWorld
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Sending plays and claims: what they write, the deadline and what is refused. */
class InMemorySubmitTest {
    private val table = Table()

    @Test
    fun aPlayThatGoesOnOnlyCounts() =
        runTest {
            val ana = table.device("Ana")
            val before = table.started(ana, table.device("Bea"))
            table.now += 5
            val play = ana.submission(1, Next.Same)

            assertEquals(DONE, ana.repository.submit(table.id, play))

            assertEquals(before.copy(last = 1, updatedAt = table.now), table.game)
            assertEquals(
                OnlineResult.Success(listOf(play.copy(at = table.now))),
                ana.repository.submissionsAfter(table.id, 0, 1),
            )
        }

    @Test
    fun aPlayThatClosesTheTurnGivesItWithANewDeadline() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val before = table.started(ana, bea)
            table.now += 5

            assertEquals(DONE, ana.repository.submit(table.id, ana.submission(1, Next.Turn(bea.me))))

            assertEquals(
                before.copy(last = 1, turn = bea.me, turnStartedAt = table.now, updatedAt = table.now),
                table.game,
            )
        }

    @Test
    fun aPlayOrAClaimThatEndsTheGameFinishesIt() =
        runTest {
            for (kind in SubmissionKind.entries) {
                val table = Table()
                val ana = table.device("Ana")
                val bea = table.device("Bea")
                val before = table.started(ana, bea)
                table.passDeadline()
                val author = if (kind == SubmissionKind.PLAY) ana else bea

                assertEquals(DONE, author.repository.submit(table.id, author.submission(1, Next.Over, kind)))

                assertEquals(
                    before.copy(
                        last = 1,
                        turn = null,
                        state = OnlineGameState.FINISHED,
                        missed = mapOf(ana.me to if (kind == SubmissionKind.PLAY) 0 else 1, bea.me to 0),
                        updatedAt = table.now,
                    ),
                    table.game,
                )
                table.assertRefused(OnlineError.GameClosed(OnlineGameState.FINISHED)) {
                    ana.repository.submit(table.id, ana.submission(2, Next.Same))
                }
            }
        }

    /** The table of docs/online.md, section 4: submissions 6 to 12, with a double turn of each player. */
    @Test
    fun doubleTurnsRenewTheDeadlineAndCountTheMissedOnes() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            repeat(5) { ana.repository.submit(table.id, ana.submission(it + 1, Next.Same)) }

            suspend fun check(
                sent: Submission,
                turn: PlayerId,
                newDeadline: Boolean,
                missedByAna: Int,
                missedByBea: Int,
            ) {
                val deadline = table.game.turnStartedAt
                val author = listOf(ana, bea).first { it.me == sent.author }
                if (sent.kind == SubmissionKind.LOST_TURN) table.passDeadline() else table.now += MINUTE

                assertEquals(DONE, author.repository.submit(table.id, sent), "${sent.number}")

                val game = table.game
                assertEquals(sent.number, game.last)
                assertEquals(turn, game.turn, "${sent.number}")
                assertEquals(if (newDeadline) table.now else deadline, game.turnStartedAt, "${sent.number}")
                assertEquals(mapOf(ana.me to missedByAna, bea.me to missedByBea), game.missed, "${sent.number}")
            }

            val toAna = Next.Turn(ana.me)
            val toBea = Next.Turn(bea.me)
            val lost = SubmissionKind.LOST_TURN
            check(bea.submission(6, toAna, lost), ana.me, newDeadline = true, missedByAna = 1, missedByBea = 0)
            check(ana.submission(7, Next.Same), ana.me, newDeadline = false, missedByAna = 1, missedByBea = 0)
            check(ana.submission(8, toAna), ana.me, newDeadline = true, missedByAna = 0, missedByBea = 0)
            check(ana.submission(9, toBea), bea.me, newDeadline = true, missedByAna = 0, missedByBea = 0)
            check(ana.submission(10, toBea, lost), bea.me, newDeadline = true, missedByAna = 0, missedByBea = 1)
            check(bea.submission(11, Next.Same), bea.me, newDeadline = false, missedByAna = 0, missedByBea = 1)
            check(ana.submission(12, toAna, lost), ana.me, newDeadline = true, missedByAna = 0, missedByBea = 2)
        }

    /** Closing a turn and going on in the next one of the same side is one submission and one new deadline. */
    @Test
    fun aSubmissionAcrossTwoTurnsRenewsTheDeadlineOnce() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val script = Script(table.started(ana, bea))

            suspend fun send(submission: Submission) {
                table.now += MINUTE
                val author = if (submission.author == ana.me) ana else bea
                assertEquals(DONE, author.repository.submit(table.id, submission))
            }
            repeat(5) { send(script.playTurn()) }
            val closing = script.restOfTurn()

            send(script.play(*closing.toTypedArray(), GameAction.EndPhase(Side.USSR)))

            val renewed = table.now
            assertEquals(renewed, table.game.turnStartedAt)
            assertEquals(bea.me, table.game.turn)
            // What is left of that second turn does not renew it again until it closes.
            send(script.play(script.endPhase()))
            assertEquals(Next.Same, script.submissions.last().next)
            assertEquals(renewed, table.game.turnStartedAt)
        }

    @Test
    fun onlyWhoHasTheTurnPlays() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            table.started(ana, bea)

            table.assertRefused(OnlineError.NotYourTurn) {
                bea.repository.submit(table.id, bea.submission(1, Next.Same))
            }
            table.assertRefused(OnlineError.Rejected) {
                carlos.repository.submit(table.id, carlos.submission(1, Next.Same))
            }
            // Signed as somebody else.
            table.assertRefused(OnlineError.Rejected) {
                bea.repository.submit(table.id, ana.submission(1, Next.Same))
            }
        }

    @Test
    fun aTurnIsClaimedOnlyOncePastItsDeadline() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val game = table.started(ana, bea)
            val claim = bea.submission(1, Next.Turn(bea.me), SubmissionKind.LOST_TURN)
            table.now += game.setup.deadlineMinutes * MINUTE

            table.assertRefused(OnlineError.DeadlineNotOver) { bea.repository.submit(table.id, claim) }
            table.now++
            table.assertRefused(OnlineError.Rejected) {
                ana.repository.submit(table.id, ana.submission(1, Next.Turn(bea.me), SubmissionKind.LOST_TURN))
            }
            table.assertRefused(OnlineError.Rejected) { bea.repository.submit(table.id, claim.copy(next = Next.Same)) }
            assertEquals(DONE, bea.repository.submit(table.id, claim))
        }

    @Test
    fun whoIsLatePlaysWhileNobodyClaimsButKeepsTheOldDeadline() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val start = table.started(ana, bea).turnStartedAt
            table.passDeadline()

            assertEquals(DONE, ana.repository.submit(table.id, ana.submission(1, Next.Same)))
            assertEquals(start, table.game.turnStartedAt)

            val claim = bea.submission(2, Next.Turn(bea.me), SubmissionKind.LOST_TURN)
            assertEquals(DONE, bea.repository.submit(table.id, claim))
            assertEquals(1, table.game.missed[ana.me])
        }

    @Test
    fun closingTheTurnLateCountsAsOnTime() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            table.passDeadline()
            bea.repository.submit(table.id, bea.submission(1, Next.Turn(ana.me), SubmissionKind.LOST_TURN))
            table.passDeadline()

            assertEquals(DONE, ana.repository.submit(table.id, ana.submission(2, Next.Turn(bea.me))))

            assertEquals(0, table.game.missed[ana.me])
        }

    @Test
    fun aTakenNumberSaysWhoTookIt() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            val pending = ana.submission(1, Next.Same, key = TestWorld.key(100))
            val claim = bea.submission(1, Next.Turn(ana.me), SubmissionKind.LOST_TURN)
            table.passDeadline()
            bea.repository.submit(table.id, claim)

            table.assertRefused(OnlineError.TurnClaimed) { ana.repository.submit(table.id, pending) }

            // The same player from another device, and a claim that comes after a play.
            ana.repository.submit(table.id, ana.submission(2, Next.Same))
            table.assertRefused(OnlineError.OutOfDate) { ana.repository.submit(table.id, pending.copy(number = 2)) }
            table.assertRefused(OnlineError.OutOfDate) {
                bea.repository.submit(table.id, claim.copy(number = 2, key = TestWorld.key(101)))
            }
            // Numbers are not skipped.
            table.assertRefused(OnlineError.OutOfDate) { ana.repository.submit(table.id, ana.submission(4, Next.Same)) }
        }

    @Test
    fun whatTheRulesDoNotAcceptIsRejected() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            val good = ana.submission(1, Next.Same)
            val wrong =
                listOf(
                    good.copy(actions = "[]"),
                    good.copy(actions = "a".repeat(50_001)),
                    good.copy(key = "short"),
                    good.copy(key = "F".repeat(32)),
                    good.copy(next = Next.Turn(PlayerId("nobody"))),
                )

            for (submission in wrong) {
                table.assertRefused(OnlineError.Rejected) { ana.repository.submit(table.id, submission) }
            }
            assertEquals(DONE, ana.repository.submit(table.id, good.copy(actions = "a".repeat(50_000))))
            table.assertRefused(OnlineError.RoomNotFound) { ana.repository.submit(Table.gameId(9), good) }
        }

    @Test
    fun aGameHasAThousandSubmissionsAtMost() =
        runTest {
            val ana = table.device("Ana")
            table.started(ana, table.device("Bea"))
            for (n in 1..1000) assertEquals(DONE, ana.repository.submit(table.id, ana.submission(n, Next.Same)))

            table.assertRefused(OnlineError.Rejected) {
                ana.repository.submit(table.id, ana.submission(1001, Next.Same))
            }
            assertEquals(DONE, ana.repository.abandon(table.id))
        }

    @Test
    fun submissionsAreReadInOrderAndOnlyWhole() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            repeat(3) { ana.repository.submit(table.id, ana.submission(it + 1, Next.Same)) }

            val some = assertIs<OnlineResult.Success<List<Submission>>>(bea.repository.submissionsAfter(table.id, 1, 3))
            assertEquals(listOf(2, 3), some.value.map { it.number })
            assertEquals(OnlineResult.Success(emptyList()), bea.repository.submissionsAfter(table.id, 3, 3))
            table.assertRefused(OnlineError.NoConnection) { bea.repository.submissionsAfter(table.id, 1, 4) }
            val carlos = table.device("Carlos")
            table.assertRefused(OnlineError.Rejected) { carlos.repository.submissionsAfter(table.id, 0, 3) }
        }
}

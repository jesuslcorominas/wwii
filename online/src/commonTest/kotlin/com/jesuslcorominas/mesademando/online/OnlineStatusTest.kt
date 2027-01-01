package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.online.memory.MINUTE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnlineStatusTest {
    private val deadline = TestWorld.TWO.deadlineMinutes * MINUTE

    @Test
    fun `each player sees whose turn it is`() =
        desk {
            val mine = ana.open()
            val theirs = bea.open()

            assertEquals(OnlineStatus.YourTurn, mine.status)
            assertEquals(OnlineStatus.RivalTurn(ana.me), theirs.status)
            assertEquals(emptySet(), mine.notices)

            turnElsewhere()

            assertEquals(OnlineStatus.RivalTurn(bea.me), mine.status)
            assertEquals(OnlineStatus.YourTurn, theirs.status)
            assertEquals(script.state, mine.board.state)
            assertEquals(1, mine.board.submissions.size)
            assertEquals(mine.board.actions.size, mine.board.fixed)
        }

    @Test
    fun `repeating the game by parts gives the same verdict as all of it at every step`() =
        desk {
            val match = bea.open()
            while (!script.state.isOver) {
                turnElsewhere()
                val verdict = verdict(table.game, script.submissions) { script.engine }

                when (val whole = assertIs<OnlineResult.Success<Verdict>>(verdict).value) {
                    is Verdict.Finished -> assertEquals(OnlineStatus.Finished(whole.result), match.status)
                    else -> assertEquals(assertIs<Verdict.InPlay>(whole).state, match.board.state)
                }
            }
            assertIs<OnlineStatus.Finished>(match.status)
        }

    @Test
    fun `the deadline is told when it goes by although nothing arrives`() =
        desk {
            val mine = ana.open()
            val theirs = bea.open()
            val at = assertNotNull(mine.state.value.deadlineAt)

            pass(deadline)
            assertEquals(now(), at)
            assertEquals(emptySet(), mine.notices)

            pass(1)
            assertEquals(setOf<OnlineNotice>(OnlineNotice.PastDeadline), mine.notices)
            assertEquals(setOf<OnlineNotice>(OnlineNotice.RivalPastDeadline(ana.me)), theirs.notices)
        }

    @Test
    fun `a rival who has lost too many turns can be away on my turn too`() =
        desk {
            val match = bea.open()
            repeat(2) {
                while (script.active == bea.me) turnElsewhere()
                passDeadline()
                send(script.loseTurn(bea.me))
            }

            val lost = script.submissions.last()
            assertEquals(OnlineStatus.YourTurn, match.status)
            assertTrue(OnlineNotice.RivalAbsent(ana.me) in match.notices, "${match.notices}")
            assertTrue(OnlineNotice.LostTurn(ana.me, lost.number, now()) in match.notices, "${match.notices}")

            turnElsewhere()
            assertTrue(match.notices.none { it is OnlineNotice.LostTurn })
        }

    @Test
    fun `without connection the last thing known stays and is not confirmed`() =
        desk {
            val match = ana.open()
            val before = match.board.state

            ana.client.connected = false
            settle()

            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(before, match.board.state)
            assertEquals(setOf<OnlineNotice>(OnlineNotice.Unconfirmed), match.notices)

            ana.client.connected = true
            settle()
            assertEquals(emptySet(), match.notices)
        }

    @Test
    fun `a game opened without connection is loading and says why`() =
        desk {
            ana.client.connected = false
            val match = ana.open()

            assertEquals(OnlineStatus.Loading, match.status)
            assertNull(match.state.value.board)
            assertTrue(OnlineNotice.Unconfirmed in match.notices || OnlineNotice.NoConnection in match.notices)
        }

    @Test
    fun `when the quota runs out it says so and nothing is lost`() =
        desk {
            val match = ana.open()

            table.server.quotaExceeded = true
            settle()

            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(setOf(OnlineNotice.Unconfirmed, OnlineNotice.QuotaExceeded), match.notices)
        }

    @Test
    fun `a game of another version is not judged`() =
        desk {
            val newer = ana.open(appCompat = 0)
            val older = bea.open(appCompat = 2)

            assertEquals(OnlineStatus.UpdateApp, newer.status)
            assertEquals(OnlineStatus.OlderVersion(canVoid = false), older.status)
            assertEquals(emptyList(), ana.probe.readFrom + bea.probe.readFrom)
            assertEquals(refused(PlayRefusal.NotNow), newer.play(emptyList()))

            table.server.requiredCompat = 2
            val again = bea.open(appCompat = 2)
            assertEquals(OnlineStatus.OlderVersion(canVoid = true), again.status)
            assertEquals(OnlineResult.Success(Unit), again.voidOutdated())
            settle()
            assertEquals(OnlineStatus.Voided, again.status)
            assertEquals(OnlineStatus.Voided, newer.status)
        }

    @Test
    fun `a game with data this app does not have cannot be checked but can be left`() =
        desk {
            engineFor = { null }
            val match = ana.open()

            assertEquals(OnlineStatus.Unverifiable, match.status)
            assertNull(match.state.value.board)
            assertEquals(OnlineResult.Success(Unit), match.abandon())
            assertEquals(OnlineGameState.ABANDONED, table.game.state)
        }

    @Test
    fun `who leaves loses`() =
        desk {
            val match = bea.open()
            turnElsewhere()

            ana.client.repository.abandon(table.id)
            settle()

            assertEquals(OnlineStatus.Left(ana.me, closedLegalGame = false), match.status)
        }

    @Test
    fun `who closes a legal game as not valid loses it`() =
        desk {
            val match = bea.open()
            turnElsewhere()

            ana.client.repository.invalidate(table.id, 1)
            settle()

            assertEquals(OnlineStatus.Left(ana.me, closedLegalGame = true), match.status)
        }
}

package com.jesuslcorominas.mesademando.online

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OnlineMatchCloseTest {
    private val done = OnlineResult.Success(Unit)

    private fun failure(error: OnlineError) = OnlineResult.Failure(error)

    @Test
    fun `a turn is claimed once its deadline is over`() =
        desk {
            val match = bea.open()
            passDeadline()

            assertEquals(PlayOutcome.Committed, match.claim())
            settle()
            script.loseTurn(bea.me)

            assertEquals(script.state, match.board.state)
            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(1, table.game.missed[ana.me])
            // It was not read again, so it is not known when it got in.
            assertEquals(setOf<OnlineNotice>(OnlineNotice.LostTurn(ana.me, 1, at = null)), match.notices)
        }

    @Test
    fun `a game can be left with whatever keeps it from being sent`() =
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
                    deployed()
                    val match = ana.open()
                    repeat(9) { ana.probe.submitErrors += error }
                    play(match, listOf(script.endPhase()))
                    assertTrue(OnlineNotice.PendingSubmission in match.notices, "$error")

                    assertEquals(done, match.abandon(), "$error")
                    settle()

                    assertEquals(OnlineGameState.ABANDONED, table.game.state, "$error")
                    assertEquals(OnlineStatus.Left(ana.me, closedLegalGame = false), match.status, "$error")
                    assertEquals(emptySet(), match.notices, "$error")
                    assertEquals(
                        SavedPlay.Nothing,
                        LocalPlayStore(ana.store, ana.me, table.id).load(),
                        "$error",
                    )
                    assertEquals(1, ana.probe.submitted.size, "$error")
                }
            }
        }

    @Test
    fun `leaving drops the draft too`() =
        desk {
            val match = ana.open()
            play(match, script.restOfTurn().take(1))

            assertEquals(done, match.abandon())

            assertEquals(SavedPlay.Nothing, LocalPlayStore(ana.store, ana.me, table.id).load())
            assertEquals(script.state, match.board.state)
        }

    @Test
    fun `leaving without connection changes nothing and can be tried again`() =
        desk {
            val match = ana.open()
            play(match, script.restOfTurn().take(1))
            ana.client.connected = false
            settle()

            assertEquals(failure(OnlineError.NoConnection), match.abandon())
            assertEquals(1, match.board.actions.size)

            ana.client.connected = true
            settle()
            assertEquals(done, match.abandon())
        }

    @Test
    fun `a game read before leaving does not bring it back`() =
        desk {
            val match = ana.open()
            val old = table.game
            match.abandon()

            ana.probe.injected.emit(OnlineResult.Success(old))
            settle()

            assertEquals(OnlineStatus.Left(ana.me, closedLegalGame = false), match.status)
        }

    @Test
    fun `a rival away for too long can be given up and not before`() =
        desk {
            val match = bea.open()
            assertEquals(failure(OnlineError.OutOfDate), match.dismiss(ana.me))
            repeat(2) {
                while (script.active == bea.me) turnElsewhere()
                passDeadline()
                send(script.loseTurn(bea.me))
            }

            assertEquals(done, match.dismiss(ana.me))
            settle()

            assertEquals(OnlineStatus.Left(ana.me, closedLegalGame = false), match.status)
            assertEquals(bea.me, table.game.closedBy)
        }

    @Test
    fun `a game of this version cannot be voided`() =
        desk {
            val match = ana.open()

            assertEquals(failure(OnlineError.Rejected), match.voidOutdated())
            assertEquals(OnlineStatus.YourTurn, match.status)
        }
}

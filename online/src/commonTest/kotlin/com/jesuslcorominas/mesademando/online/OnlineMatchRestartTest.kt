package com.jesuslcorominas.mesademando.online

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What is left when the app or the screen goes at each moment. */
class OnlineMatchRestartTest {
    /** The scope of an app that the system can kill. */
    private fun Desk.process() = CoroutineScope(scope.backgroundScope.coroutineContext + Job())

    private fun Desk.plays(device: Device) = LocalPlayStore(device.store, device.me, table.id)

    @Test
    fun `a draft comes back`() =
        desk {
            val process = process()
            val match = ana.open(process)
            val draft = script.restOfTurn().take(1)
            play(match, draft)
            process.cancel()

            val again = ana.open()

            assertEquals(draft, again.board.actions)
            assertEquals(0, again.board.fixed)
            assertEquals(emptySet(), again.notices)
            assertEquals(PlayOutcome.Kept, again.play(emptyList()))
        }

    @Test
    fun `a draft does not come back if the turn was claimed or played elsewhere`() =
        desk {
            val process = process()
            play(ana.open(process), script.restOfTurn().take(1))
            process.cancel()
            passDeadline()
            send(script.loseTurn(bea.me))

            val again = ana.open()

            val lost = OnlineNotice.PlayDiscarded(DiscardReason.Refused(OnlineError.TurnClaimed))
            assertTrue(lost in again.notices, "${again.notices}")
            assertEquals(script.state, again.board.state)
            assertEquals(SavedPlay.Nothing, plays(ana).load())
        }

    @Test
    fun `if the app dies before saving a play the draft before it is what comes back`() =
        desk {
            val process = process()
            val match = ana.open(process)
            val turn = script.restOfTurn()
            play(match, turn.take(1))
            ana.store.stuck = true
            val playing = scope.async(start = CoroutineStart.UNDISPATCHED) { match.play(turn) }
            settle()
            process.cancel()
            ana.store.stuck = false

            // The dice were never shown: it was not told that the play was saved.
            assertEquals(refused(PlayRefusal.NotNow), playing.await())
            assertEquals(turn.take(1), ana.open().board.actions)
            assertEquals(emptyList(), ana.probe.submitted)
        }

    @Test
    fun `a claim saved and not sent is sent too`() =
        desk {
            val process = process()
            val match = bea.open(process)
            passDeadline()
            bea.probe.submitErrors += OnlineError.NoConnection
            match.claim()
            settle()
            process.cancel()

            val again = bea.open()

            assertEquals(1, table.game.last)
            assertEquals(OnlineStatus.YourTurn, again.status)
            assertEquals(
                1,
                bea.probe.submitted
                    .toSet()
                    .size,
            )
        }

    @Test
    fun `what was saved and not sent is sent with the same key`() =
        desk {
            val process = process()
            val match = ana.open(process)
            ana.probe.submitErrors += OnlineError.NoConnection
            play(match, script.restOfTurn())
            process.cancel()
            assertEquals(0, table.game.last)

            val again = ana.open()

            assertEquals(1, table.game.last)
            assertEquals(
                1,
                ana.probe.submitted
                    .toSet()
                    .size,
            )
            assertEquals(OnlineStatus.RivalTurn(bea.me), again.status)
            assertEquals(emptySet(), again.notices)
            assertEquals(SavedPlay.Nothing, plays(ana).load())
        }

    @Test
    fun `what got in without an answer is not sent twice`() =
        desk {
            deployed()
            val process = process()
            val match = ana.open(process)
            val end = script.endPhase()
            play(match, listOf(end))
            // As if the app had died before erasing it.
            val sent = ana.probe.submitted.single()
            plays(ana).save(LocalPlay(after = sent.number, pending = listOf(sent), draft = listOf()))
            process.cancel()

            val again = ana.open()

            assertEquals(4, table.game.last)
            assertEquals(emptySet(), again.notices)
            assertEquals(SavedPlay.Nothing, plays(ana).load())
            assertEquals(PlayOutcome.Committed, play(again, listOf(end)))
            assertEquals(5, table.game.last)
        }

    @Test
    fun `if the app dies while sending it does not stay as sending`() =
        desk {
            val process = process()
            val match = ana.open(process)
            ana.probe.submitMillis = 5_000
            assertEquals(PlayOutcome.Committed, match.play(script.restOfTurn()))
            assertTrue(OnlineNotice.Sending in match.notices)
            val waiting = scope.async(start = CoroutineStart.UNDISPATCHED) { match.abandon() }

            process.cancel()
            settle()

            assertEquals(setOf<OnlineNotice>(OnlineNotice.PendingSubmission), match.notices)
            assertIs<OnlineResult.Failure>(waiting.await())
            assertEquals(0, table.game.last)
            assertIs<SavedPlay.Found>(plays(ana).load())

            ana.open()
            pass(5_000)
            assertEquals(1, table.game.last)
            assertEquals(
                1,
                ana.probe.submitted
                    .toSet()
                    .size,
            )
        }

    @Test
    fun `who asks being cancelled does not stop the play`() =
        desk {
            val match = ana.open()
            val turn = script.restOfTurn()
            val asking = scope.launch(start = CoroutineStart.UNDISPATCHED) { match.play(turn) }

            asking.cancel()
            settle()

            assertEquals(1, table.game.last)
            assertEquals(emptySet(), match.notices)
        }

    @Test
    fun `leaving the screen finishes what is being sent`() =
        desk {
            val app = ana.app()
            val match = app.match(table.id)
            settle()
            ana.probe.submitMillis = 5_000
            match.play(script.restOfTurn())
            match.close()
            val again = app.match(table.id)
            settle()

            assertNotSame(match, again)
            assertEquals(OnlineStatus.Loading, again.status)
            pass(5_000)

            assertEquals(1, table.game.last)
            assertEquals(1, ana.probe.submitted.size)
            assertEquals(emptySet(), match.notices)
            assertEquals(OnlineStatus.RivalTurn(bea.me), again.status)
            assertEquals(1, ana.probe.mostListening)
        }

    @Test
    fun `leaving the screen without connection keeps what was not sent`() =
        desk {
            val app = ana.app()
            val match = app.match(table.id)
            settle()
            ana.probe.submitMillis = 8_000
            ana.probe.submitErrors += OnlineError.NoConnection
            match.play(script.restOfTurn())
            match.close()
            pass(8_000)

            assertTrue(OnlineNotice.PendingSubmission in match.notices)
            assertTrue(OnlineNotice.Sending !in match.notices)
            assertIs<SavedPlay.Found>(plays(ana).load())
            assertEquals(1, ana.probe.submitted.size)
        }

    @Test
    fun `it is the same match until it is closed and then it takes nothing`() =
        desk {
            val app = ana.app()
            val match = app.match(table.id)
            settle()
            assertSame(match, app.match(table.id))

            match.close()
            settle()

            assertEquals(refused(PlayRefusal.NotNow), match.play(script.restOfTurn()))
            assertEquals(refused(PlayRefusal.NotNow), match.claim())
            assertIs<OnlineResult.Failure>(match.abandon())
            assertEquals(0, ana.probe.listening)
            assertEquals(OnlineGameState.PLAYING, table.game.state)
        }

    @Test
    fun `a saved text that cannot be read is said and the game goes on`() =
        desk {
            ana.store.write(ana.me, "play.${table.id.value}", "{")

            val match = ana.open()

            val unreadable = OnlineNotice.PlayDiscarded(DiscardReason.Unreadable)
            assertEquals(setOf<OnlineNotice>(unreadable), match.notices)
            assertEquals(SavedPlay.Nothing, plays(ana).load())
            assertEquals(PlayOutcome.Committed, play(match, script.restOfTurn()))
            assertEquals(emptySet(), match.notices)
        }

    @Test
    fun `if the device cannot read what it saved it says so and does not erase it`() =
        desk {
            val process = process()
            ana.probe.submitErrors += OnlineError.NoConnection
            play(ana.open(process), script.restOfTurn())
            process.cancel()
            ana.store.unreadable = true
            val second = process()

            val match = ana.open(second)

            val unreadable = OnlineNotice.PlayDiscarded(DiscardReason.Unreadable)
            assertEquals(setOf<OnlineNotice>(unreadable), match.notices)
            assertEquals(OnlineStatus.YourTurn, match.status)
            second.cancel()
            ana.store.unreadable = false

            ana.open()
            assertEquals(1, table.game.last)
            assertEquals(
                1,
                ana.probe.submitted
                    .toSet()
                    .size,
            )
        }

    @Test
    fun `a saved play the engine does not take is never sent`() =
        desk {
            val good = script.write(*script.restOfTurn().toTypedArray())
            val bad =
                listOf(
                    LocalPlay(after = 1, pending = listOf(good.copy(next = Next.Same))),
                    LocalPlay(after = 1, pending = listOf(good.copy(actions = "[{}]"))),
                    LocalPlay(after = 2, pending = listOf(good.copy(number = 2))),
                    LocalPlay(after = 0, draft = script.restOfTurn()),
                )
            for (play in bad) {
                val process = process()
                plays(ana).save(play)

                val match = ana.open(process)

                val unreadable = OnlineNotice.PlayDiscarded(DiscardReason.Unreadable)
                assertEquals(setOf<OnlineNotice>(unreadable), match.notices, "$play")
                assertEquals(OnlineStatus.YourTurn, match.status)
                process.cancel()
            }
            assertEquals(emptyList(), ana.probe.submitted)
        }
}

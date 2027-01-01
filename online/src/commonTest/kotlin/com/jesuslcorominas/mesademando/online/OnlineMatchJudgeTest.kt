package com.jesuslcorominas.mesademando.online

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A game is closed as not valid only after reading all of it again (docs/online.md, section 7). */
class OnlineMatchJudgeTest {
    /** Ana closes her turn saying that she has the next one too. */
    private fun Desk.illegal(): Submission =
        script.write(*script.restOfTurn().toTypedArray()).copy(next = Next.Turn(ana.me))

    @Test
    fun `an illegal submission closes the game after reading everything again`() =
        desk {
            turnElsewhere()
            val match = bea.open()
            // Hers: it is known without having been read.
            while (script.active == bea.me) {
                val turn = script.restOfTurn()
                play(match, turn)
                script.play(*turn.toTypedArray())
            }
            bea.probe.readFrom.clear()
            val number = script.submissions.size + 1

            send(illegal())

            assertEquals(listOf(number - 1, 0), bea.probe.readFrom)
            assertEquals(listOf(number), bea.probe.invalidated)
            assertEquals(OnlineGameState.INVALID, table.game.state)
            assertEquals(OnlineStatus.Invalid(ana.me, number), match.status)
            assertEquals(script.state, match.board.state)
            assertTrue(match.board.submissions.all { it.at != null })
            assertEquals(refused(PlayRefusal.NotNow), match.play(match.board.actions))
            assertEquals(1, bea.probe.mostListening)
        }

    @Test
    fun `if it is legal when read again the game goes on and nobody is blamed`() =
        desk {
            val match = bea.open()
            var spoiled = false
            bea.probe.tamper = { read ->
                if (spoiled) read else read.map { it.copy(next = Next.Over) }.also { spoiled = true }
            }

            turnElsewhere()

            assertEquals(listOf(0, 0), bea.probe.readFrom)
            assertEquals(emptyList(), bea.probe.invalidated)
            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(script.state, match.board.state)
            assertEquals(PlayOutcome.Committed, play(match, script.restOfTurn()))
        }

    @Test
    fun `while it cannot be read again nobody is blamed`() =
        desk {
            val match = bea.open()
            bea.probe.tamper = {
                // The first reading arrives; the second does not.
                if (bea.probe.readFrom.size == 1) bea.probe.readErrors += OnlineError.NoConnection
                it
            }

            send(illegal())

            assertEquals(OnlineStatus.Loading, match.status)
            assertTrue(OnlineNotice.NoConnection in match.notices, "${match.notices}")
            assertEquals(refused(PlayRefusal.NotNow), match.claim())
            assertEquals(emptyList(), bea.probe.invalidated)

            match.retry()
            settle()
            assertEquals(listOf(1), bea.probe.invalidated)
            assertEquals(OnlineStatus.Invalid(ana.me, 1), match.status)
        }

    @Test
    fun `if it cannot be closed it says whose it is and closes it when the connection is back`() =
        desk {
            val match = bea.open()
            bea.probe.invalidateErrors += OnlineError.NoConnection

            send(illegal())

            assertEquals(OnlineStatus.IllegalSubmission(ana.me, 1), match.status)
            assertEquals(refused(PlayRefusal.NotNow), match.play(match.board.actions))

            bea.client.connected = false
            settle()
            bea.client.connected = true
            settle()

            assertEquals(OnlineStatus.Invalid(ana.me, 1), match.status)
            assertEquals(listOf(1, 1), bea.probe.invalidated)
            assertEquals(listOf(0, 0), bea.probe.readFrom)
        }

    @Test
    fun `it is closed by itself although the connection took several goes to read it`() =
        desk {
            val match = bea.open()
            repeat(3) { bea.probe.readErrors += OnlineError.NoConnection }
            send(illegal())

            repeat(3) {
                bea.client.connected = false
                settle()
                bea.client.connected = true
                settle()
            }

            assertEquals(OnlineStatus.Invalid(ana.me, 1), match.status)
            assertEquals(listOf(1), bea.probe.invalidated)
        }

    @Test
    fun `a game already closed for it is not closed again`() =
        desk {
            bea.open()
            send(illegal())

            val match = ana.open()

            assertEquals(OnlineStatus.Invalid(ana.me, 1), match.status)
            assertEquals(emptyList(), ana.probe.invalidated)
        }

    @Test
    fun `leaving after sending something illegal does not win`() =
        desk {
            send(illegal())
            bea.client.repository.abandon(table.id)

            val match = bea.open()

            assertEquals(OnlineStatus.Invalid(ana.me, 1), match.status)
            assertEquals(OnlineGameState.INVALID, table.game.state)
        }
}

package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.AutoPlacement
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OnlineMatchPlayTest {
    private fun Desk.placements() = AutoPlacement.placeActive(script.engine.context, script.state)

    @Test
    fun `what is undone before sending is never sent`() =
        desk {
            val match = ana.open()
            val theirs = bea.open()
            val placing = placements()

            assertEquals(PlayOutcome.Kept, play(match, placing))
            assertEquals(placing, match.board.actions)
            assertEquals(0, match.board.fixed)
            assertEquals(PlayOutcome.Kept, match.play(placing.take(1)))
            assertEquals(placing.take(1), match.board.actions)
            assertEquals(PlayOutcome.Kept, match.play(emptyList()))
            assertEquals(script.state, match.board.state)
            assertEquals(0, table.game.last)

            val turn = script.restOfTurn()
            assertEquals(PlayOutcome.Committed, play(match, turn))

            assertEquals(1, table.game.last)
            assertEquals(turn, theirs.board.actions)
            assertEquals(OnlineStatus.RivalTurn(bea.me), match.status)
            assertEquals(turn.size, match.board.fixed)
            assertEquals(emptySet(), match.notices)
        }

    @Test
    fun `what is sent cannot be changed`() =
        desk {
            deployed()
            val match = ana.open()
            val before = match.board.actions
            assertEquals(PlayOutcome.Committed, play(match, listOf(script.endPhase())))

            assertEquals(refused(PlayRefusal.Outdated), match.play(before))
            assertEquals(refused(PlayRefusal.Outdated), match.play(before.dropLast(1) + script.endPhase()))

            assertEquals(4, table.game.last)
            assertEquals(before + script.endPhase(), match.board.actions)
        }

    @Test
    fun `the same list twice plays it once`() =
        desk {
            deployed()
            val match = ana.open()
            val list = match.board.actions + script.endPhase()

            val answers = listOf(scope.async { match.play(list) }, scope.async { match.play(list) }).awaitAll()
            settle()
            val third = match.play(list)

            assertEquals(listOf(PlayOutcome.Committed, PlayOutcome.Kept), answers)
            assertEquals(PlayOutcome.Kept, third)
            assertEquals(1, ana.probe.submitted.size)
            assertEquals(4, table.game.last)
        }

    @Test
    fun `a list worked out before the turn was claimed is refused`() =
        desk {
            deployed()
            val match = ana.open()
            val end = script.endPhase()
            play(match, listOf(end))
            script.play(end)
            val old = match.board.actions + end
            passDeadline()
            send(script.loseTurn(bea.me))
            while (script.active == bea.me) turnElsewhere()

            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(refused(PlayRefusal.Outdated), match.play(old))
            assertEquals(1, ana.probe.submitted.size)
        }

    @Test
    fun `several submissions of one play go in order`() =
        desk {
            turnElsewhere()
            val match = bea.open()
            val first = script.restOfTurn()
            script.play(*first.toTypedArray())
            val second = script.restOfTurn()

            assertEquals(PlayOutcome.Committed, play(match, first + second))

            assertEquals(listOf(2, 3), bea.probe.submitted.map { it.number })
            assertEquals(3, table.game.last)
            assertEquals(ana.me, table.game.turn)
            assertEquals(
                2,
                bea.probe.submitted
                    .distinctBy { entry -> entry.key }
                    .size,
            )
        }

    @Test
    fun `it answers when the play is saved and not when it arrives`() =
        desk {
            deployed()
            val match = ana.open()
            ana.probe.submitMillis = 10_000

            val outcome = match.play(match.board.actions + script.endPhase())

            assertEquals(PlayOutcome.Committed, outcome)
            assertEquals(3, table.game.last)
            assertEquals(match.board.actions.size, match.board.fixed)
            assertTrue(OnlineNotice.Sending in match.notices)
            assertIs<SavedPlay.Found>(LocalPlayStore(ana.store, ana.me, table.id).load())

            pass(10_000)
            assertEquals(4, table.game.last)
            assertEquals(emptySet(), match.notices)
            assertEquals(SavedPlay.Nothing, LocalPlayStore(ana.store, ana.me, table.id).load())
        }

    @Test
    fun `what the rules do not allow changes nothing`() =
        desk {
            val match = ana.open()
            val theirs = bea.open()
            val placing = placements()

            val illegal = match.play(placing + placing.first())

            val reason = assertIs<PlayRefusal.Illegal>(assertIs<PlayOutcome.Refused>(illegal).reason)
            assertEquals(placing.size, reason.index)
            assertEquals(emptyList(), match.board.actions)
            assertEquals(refused(PlayRefusal.NotNow), theirs.play(script.restOfTurn()))
            assertEquals(refused(PlayRefusal.NotNow), match.claim())
            assertEquals(0, table.game.last)
        }

    @Test
    fun `what cannot be saved is not sent`() =
        desk {
            val match = ana.open()
            ana.store.broken = true

            assertEquals(refused(PlayRefusal.NotStored), play(match, script.restOfTurn()))
            assertEquals(emptyList(), ana.probe.submitted)
            assertEquals(emptyList(), match.board.actions)

            ana.store.broken = false
            assertEquals(PlayOutcome.Committed, play(match, script.restOfTurn()))
            assertEquals(1, table.game.last)
        }

    @Test
    fun `a game without room for all of a play does not take any of it`() =
        desk {
            turnElsewhere()
            val match = bea.open(maxSubmissions = 2)
            val first = script.restOfTurn()
            script.play(*first.toTypedArray())
            val both = first + script.restOfTurn()

            assertEquals(refused(PlayRefusal.TooManySubmissions), play(match, both))
            assertEquals(SavedPlay.Nothing, LocalPlayStore(bea.store, bea.me, table.id).load())
            assertEquals(1, table.game.last)

            assertEquals(PlayOutcome.Committed, play(match, first))
            assertEquals(2, table.game.last)
            assertEquals(OnlineStatus.YourTurn, match.status)
            assertEquals(refused(PlayRefusal.TooManySubmissions), play(match, script.restOfTurn()))
            assertEquals(OnlineResult.Success(Unit), match.abandon())
        }

    @Test
    fun `a turn cannot be claimed without room for it`() =
        desk {
            turnElsewhere()
            val match = ana.open(maxSubmissions = 1)
            passDeadline()

            assertEquals(refused(PlayRefusal.TooManySubmissions), match.claim())
            assertEquals(1, table.game.last)
        }

    @Test
    fun `a whole game between three, each with their own app`() =
        desk(TestWorld.THREE) {
            val matches = devices.associate { it.me to it.open() }

            while (!script.state.isOver) {
                val turn = script.restOfTurn()
                val active = script.active
                assertEquals(OnlineStatus.YourTurn, matches.getValue(active).status)
                for ((player, match) in matches) {
                    if (player != active) assertEquals(OnlineStatus.RivalTurn(active), match.status)
                }
                assertEquals(PlayOutcome.Committed, play(matches.getValue(active), turn))
                script.play(*turn.toTypedArray())
            }

            val ends = matches.values.map { assertIs<OnlineStatus.Finished>(it.status).result }
            assertEquals(List(3) { script.state.result }, ends.toList<Any?>())
            assertEquals(OnlineGameState.FINISHED, table.game.state)
        }
}

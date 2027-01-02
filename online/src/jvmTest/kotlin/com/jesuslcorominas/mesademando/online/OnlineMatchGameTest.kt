package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.PlayerId
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Whole games of the real scenarios between two apps, played by the AI, with turns lost, connections that fall
 * and answers that do not arrive.
 */
class OnlineMatchGameTest {
    @Test
    fun `both apps see the same end of every scenario whatever happens to the network`() =
        runTest {
            assertEquals(6, RealGames.engines.size)
            for ((ids, engine) in RealGames.engines) {
                newDesk(RealGames.setupOf(ids, engine)).also { it.engineFor = { engine } }.playAll(ids, engine)
            }
        }

    @Test
    fun `a game goes from its code to its end and both lists keep the result`() =
        runTest {
            val (ids, engine) = RealGames.engines.entries.first()
            val setup = RealGames.setupOf(ids, engine)
            emptyDesk(setup).run {
                engineFor = { engine }
                val (mine, theirs) = devices.map { it.app() }
                val room = createRoom(mine, setup)
                val list = look(mine)
                val found = assertIs<RoomPreview.Joinable>(theirs.preview(room.code)).game
                assertEquals(OnlineResult.Success(Unit), theirs.join(found.id, "Bea"))
                settle()
                assertEquals(OnlineGameState.PLAYING, table.game.state)
                list.leave()

                playAll(ids, engine)

                val ends =
                    listOf(mine, theirs).map { app ->
                        assertIs<OnlineResult.Success<List<GameEntry>>>(app.closed()).value.single().status
                    }
                assertEquals(1, ends.distinct().size)
                assertIs<OnlineStatus.Finished>(ends.first())
            }
        }

    private suspend fun Desk.playAll(
        ids: Pair<String, String>,
        engine: GameEngine,
    ) {
        val began = System.nanoTime()
        val matches = devices.associateWith { it.open() }

        fun other(device: Device) = devices.first { it != device }
        var plays = 0
        var turns = 0
        var claims = 0
        var faults = 0
        var turn: Pair<Int, PlayerId>? = null

        while (matches.values.any { it.status !is OnlineStatus.Finished }) {
            val active = devices.first { matches.getValue(it).status == OnlineStatus.YourTurn }
            val mine = matches.getValue(active)
            val theirs = matches.getValue(other(active))
            val state = mine.board.state
            if (turn != state.turn to active.me) {
                turn = state.turn to active.me
                turns++
            }

            if (turns % 5 == 0) {
                passDeadline()
                assertEquals(PlayOutcome.Committed, theirs.claim(), "$ids")
                settle()
                claims++
                // The next pass starts another turn, also if it is of the same player.
                turn = null
                turns++
            } else {
                for (actions in RealGames.phase(engine, state)) {
                    when (++plays % 7) {
                        2 -> active.client.loseNextResponse()
                        4 -> active.probe.submitErrors += OnlineError.NoConnection
                    }
                    assertEquals(PlayOutcome.Committed, play(mine, actions), "$ids")
                    if (OnlineNotice.PendingSubmission in mine.notices) {
                        faults++
                        active.client.connected = false
                        settle()
                        active.client.connected = true
                        settle()
                    }
                    assertTrue(OnlineNotice.PendingSubmission !in mine.notices, "$ids: ${mine.notices}")
                }
            }
            assertEquals(
                matches.values
                    .first()
                    .board.state,
                matches.values
                    .last()
                    .board.state,
                "$ids",
            )
        }

        assertTrue(claims > 0 && faults > 0, "$ids: $claims claims, $faults faults")
        val ends = matches.values.map { assertIs<OnlineStatus.Finished>(it.status).result }
        assertEquals(1, ends.distinct().size, "$ids")
        assertEquals(OnlineGameState.FINISHED, table.game.state)
        val all =
            table.server.data.value.submissions
                .getValue(table.id)
        val verdict = verdict(table.game, all) { engine }
        assertEquals(ends.first(), assertIs<Verdict.Finished>(assertIs<OnlineResult.Success<*>>(verdict).value).result)
        println(
            "$ids: ${all.size} submissions, $claims claims, $faults faults, " +
                "${devices.sumOf { it.probe.submitted.size }} sendings, " +
                "${devices.sumOf { it.probe.readFrom.size }} readings of submissions, " +
                "${(System.nanoTime() - began) / 1_000_000} ms",
        )
    }
}

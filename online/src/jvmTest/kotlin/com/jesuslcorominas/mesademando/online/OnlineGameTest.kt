package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.Sha256
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.online.memory.InMemoryClient
import com.jesuslcorominas.mesademando.online.memory.InMemoryOnline
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Whole games of the real scenarios, played by the AI through the in-memory server, with turns lost now and then. */
class OnlineGameTest {
    private val id = OnlineGameId("game0000000000000001")

    private fun <T> value(result: OnlineResult<T>): T = assertIs<OnlineResult.Success<T>>(result, "$result").value

    private fun setupOf(
        ids: Pair<String, String>,
        engine: GameEngine,
    ): OnlineGameSetup {
        val first = engine.start(0).activeSide
        val sides = engine.context.playingSides
        // The creator has the last side, so it is not always who starts.
        val seats = sides.associateWith { if (it == sides.last()) 0 else 1 }
        return TestWorld.TWO.copy(
            scenario = ids.first,
            ruleset = ids.second,
            sides = seats,
            firstSeat = seats.getValue(first),
        )
    }

    @Test
    fun `the seat that starts does not depend on the seed`() {
        assertEquals(6, RealGames.engines.size)
        for ((ids, engine) in RealGames.engines) {
            val first =
                engine.context.turnSequence
                    .first()
                    .position.side

            for (seed in listOf(Long.MIN_VALUE, -1L, 0L, 1939L, Long.MAX_VALUE)) {
                assertEquals(first, engine.start(seed).activeSide, "$ids")
            }
            assertTrue(setupOf(ids, engine).fits(engine), "$ids")
        }
    }

    @Test
    fun `both players and the engine agree on how every scenario ends`() {
        for ((ids, engine) in RealGames.engines) runTest { play(ids, engine) }
    }

    private suspend fun play(
        ids: Pair<String, String>,
        engine: GameEngine,
    ) {
        val began = System.nanoTime()
        var now = TestWorld.START
        val server = InMemoryOnline(clock = { now })
        val devices = List(2) { server.client().also { it.account.playWithoutAccount("Player") } }
        val (creator, guest) = devices
        val setup = setupOf(ids, engine)
        value(creator.repository.create(id, setup, "Creator", Sha256.hex(TestWorld.HALVES[0])))
        value(guest.repository.join(id, "Guest", TestWorld.HALVES[1]))
        value(creator.repository.start(id, TestWorld.HALVES[0]))

        fun deviceOf(game: OnlineGame): InMemoryClient =
            devices.first {
                it.account.player.value
                    ?.id == game.turn
            }

        suspend fun game(): OnlineGame = value(creator.repository.observeGame(id).first())
        val start = game()
        var state = checkNotNull(initialState(start, engine))
        var turns = 0
        var claims = 0

        suspend fun send(
            device: InMemoryClient,
            kind: SubmissionKind,
            actions: List<GameAction>,
        ) {
            val before = state
            for (action in actions) state = assertIs<ActionResult.Applied>(engine.apply(state, action)).state
            val number = game().last + 1
            val submission =
                Submission(
                    number = number,
                    author = checkNotNull(device.account.player.value).id,
                    kind = kind,
                    actions = GameJson.encodeActions(actions),
                    next = nextAfter(start, before, state),
                    key = TestWorld.key(number),
                )
            value(device.repository.submit(id, submission))
        }

        while (!state.isOver) {
            val owner = deviceOf(game())
            if (state.phase ==
                engine.context.turnSequence
                    .phasesOf(state.turn)
                    .first()
            ) {
                turns++
            }
            if (turns % 5 == 0) {
                claims++
                turns++
                now += setup.deadlineMinutes * 60_000L + 1
                send(
                    devices.first { it != owner },
                    SubmissionKind.LOST_TURN,
                    listOf(GameAction.LoseTurn(state.activeSide)),
                )
            } else {
                for (actions in RealGames.phase(engine, state)) {
                    now += 1_000
                    send(owner, SubmissionKind.PLAY, actions)
                }
            }
        }

        assertTrue(claims > 0, "$ids: no turn was lost")
        for (device in devices) {
            val game = value(device.repository.observeGame(id).first())
            val submissions = value(device.repository.submissionsAfter(id, 0, game.last))
            assertEquals(OnlineGameState.FINISHED, game.state)
            val verdict = verdict(game, submissions) { agreed -> RealGames.engines[agreed.scenario to agreed.ruleset] }
            assertEquals(OnlineResult.Success(Verdict.Finished(checkNotNull(state.result), state)), verdict, "$ids")
        }
        val all = value(creator.repository.submissionsAfter(id, 0, game().last))
        println(
            "$ids: ${state.result}, ${all.size} submissions, ${all.sumOf { it.actions.length }} characters, " +
                "$claims lost turns, ${(System.nanoTime() - began) / 1_000_000} ms",
        )
    }
}

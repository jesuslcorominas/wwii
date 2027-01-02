package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.map.HexCoord
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Submissions that can be read but nobody honest would send, on positions of every phase of the real scenarios:
 * things that do not exist, absurd amounts and coordinates, and actions of another phase. The replay always
 * answers, and the engine itself rejects them instead of failing.
 */
class HostileSubmissionTest {
    /** Reproducible: a failure says the action, and the seed is fixed. */
    private val random = Random(SEED)

    @Test
    fun `hostile actions never break the replay nor the engine`() {
        var checked = 0
        val failures = mutableListOf<String>()
        for ((ids, engine) in RealGames.engines) {
            for (state in positions(engine)) {
                val game = gameOf(engine)
                repeat(ACTIONS_PER_POSITION) {
                    val action = hostile(engine, state)
                    val accepted =
                        try {
                            engine.apply(state, action) is ActionResult.Applied
                        } catch (e: Exception) {
                            failures += "$ids ${state.position}: $e with ${action.toString().take(200)}"
                            false
                        }
                    val submission =
                        Submission(
                            number = 1,
                            author = checkNotNull(game.playerOf(state.activeSide)),
                            kind = SubmissionKind.PLAY,
                            actions = GameJson.encodeActions(listOf(action)),
                            // Never what comes next, so whatever the engine accepts is illegal anyway.
                            next = Next.Turn(NOBODY),
                            key = TestWorld.key(1),
                        )
                    val replay = assertIs<GameReplay.Illegal>(replay(game, listOf(submission), engine, state))
                    val expected = if (accepted) SubmissionIssue.WRONG_NEXT else SubmissionIssue.REJECTED
                    assertEquals(expected, replay.issue, "$ids ${state.position}: ${action.toString().take(200)}")
                    checked++
                }
            }
        }
        println("$checked hostile actions, ${failures.size} made the engine fail")
        assertTrue(failures.isEmpty(), failures.distinct().take(10).joinToString("\n"))
    }

    private fun gameOf(engine: GameEngine): OnlineGame {
        val seats =
            engine.context.playingSides
                .withIndex()
                .associate { (seat, side) -> side to seat }
        return TestWorld.started(TestWorld.TWO.copy(sides = seats))
    }

    /** The start of each phase of the first turns, played by the AI, and halfway through it. */
    private fun positions(engine: GameEngine): List<GameState> {
        val positions = mutableListOf<GameState>()
        var state = engine.start(SEED.toLong())
        while (!state.isOver && positions.size < POSITIONS) {
            val actions = RealGames.phase(engine, state).flatten()
            actions.forEachIndexed { index, action ->
                if (index == 0 || index == actions.size / 2) positions += state
                state = assertIs<ActionResult.Applied>(engine.apply(state, action)).state
            }
        }
        return positions
    }

    private fun hostile(
        engine: GameEngine,
        state: GameState,
    ): GameAction {
        val side = state.activeSide
        return when (random.nextInt(6)) {
            0 -> GameAction.PlaceCounter(side, counter(state), hex(engine, state))
            1 -> GameAction.MoveCounter(side, counter(state), hexes(engine, state))
            2 -> GameAction.DeclareCombat(side, hexes(engine, state), List(amount()) { counter(state) })
            3 -> GameAction.Embark(side, counter(state), counter(state), hexes(engine, state))
            4 -> GameAction.Disembark(side, counter(state), hex(engine, state))
            else -> GameAction.AdvanceAfterCombat(side, counter(state), hex(engine, state))
        }
    }

    private fun amount(): Int = AMOUNTS.random(random)

    private fun counter(state: GameState): CounterId {
        val all = state.counters.keys.toList()
        val own =
            state.counters.entries
                .filter { (_, at) -> at is CounterLocation.OnMap }
                .map { (id, _) -> id }
        return when (random.nextInt(10)) {
            0 -> CounterId("nothing-${random.nextInt()}")
            in 1..3 -> all.random(random)
            else -> own.ifEmpty { all }.random(random)
        }
    }

    /** Mostly on the board, so that some get past the first checks. */
    private fun hex(
        engine: GameEngine,
        state: GameState,
    ): HexCoord =
        when (random.nextInt(20)) {
            0 -> HexCoord(EXTREMES.random(random), EXTREMES.random(random))
            1 -> HexCoord(random.nextInt(), random.nextInt())
            in 2..8 ->
                state.counters.values
                    .filterIsInstance<CounterLocation.OnMap>()
                    .map { it.hex }
                    .ifEmpty { listOf(HexCoord(0, 0)) }
                    .random(random)
            else ->
                engine.context.map.hexes
                    .random(random)
                    .coord
        }

    /** Loose hexes, or a walk from one to the next. */
    private fun hexes(
        engine: GameEngine,
        state: GameState,
    ): List<HexCoord> {
        val amount = amount()
        if (random.nextBoolean()) return List(amount) { hex(engine, state) }
        return generateSequence(hex(engine, state)) { it.neighbor(random.nextInt(6)) }.take(amount).toList()
    }

    private companion object {
        const val SEED = 193
        const val POSITIONS = 24
        const val ACTIONS_PER_POSITION = 400
        val NOBODY = PlayerId("nobody")
        val AMOUNTS = listOf(0, 1, 1, 1, 2, 2, 3, 5, 40, 1_000)
        val EXTREMES = listOf(Int.MIN_VALUE, Int.MIN_VALUE + 1, -1, 0, Int.MAX_VALUE - 1, Int.MAX_VALUE)
    }
}

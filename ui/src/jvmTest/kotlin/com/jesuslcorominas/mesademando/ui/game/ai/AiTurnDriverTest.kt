package com.jesuslcorominas.mesademando.ui.game.ai

import com.jesuslcorominas.mesademando.core.ai.AiPhase
import com.jesuslcorominas.mesademando.core.ai.AiPlayer
import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.AiTurn
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.SampleCampaign
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.RealGames
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.OtherTurnPace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The AI playing its phases in a game of the interface: same actions as the AI of `core`, at any pace. */
class AiTurnDriverTest {
    private val start: Pair<GameContext, GameState> = RealGames.atMovement(RealGames.CLASSIC)
    private val context = start.first
    private val initial = start.second
    private val aiSide = initial.activeSide

    /** Every side but the one active at the start is a person's: the AI plays the rest of that side's turn. */
    private val people: Set<Side> = Side.entries.toSet() - aiSide - Side.NEUTRAL

    private val player = HeuristicAi(AiProfiles.NORMAL)

    /** What the AI of `core` plays from the start: the reference every pace must give. */
    private val expected: List<GameAction> by lazy { AiTurn.playTurn(player, context, initial).actions }

    @Test
    fun `the driver plays the same actions as the AI of core at every level`() {
        for (level in AnimationLevel.entries) {
            val (log, _) = play(level)
            assertEquals(expected, log.actions, "level $level")
            assertTrue(log.state.activeSide != aiSide || log.state.isOver, "stops at a person's phase")
        }
    }

    @Test
    fun `every pace of the turn of the others plays the same actions at every level`() {
        for (level in listOf(AnimationLevel.FULL, AnimationLevel.NONE)) {
            for (pace in OtherTurnPace.entries) {
                val driver = AiTurnDriver(people, player, Dispatchers.Default) {}
                val log =
                    runBlocking(Dispatchers.Default) {
                        val running = async { driver.run(PlayLog.of(context, initial), { level }, pace = { pace }) {} }
                        // Step by step, «next» as soon as an action waits for it.
                        while (!running.isCompleted) {
                            if (driver.awaitingNext.value) driver.next()
                            delay(1)
                        }
                        running.await()
                    }
                assertEquals(expected, log.actions, "$pace at $level")
                assertFalse(driver.awaitingNext.value)
            }
        }
    }

    @Test
    fun `a skip in the middle of the step by step keeps the actions`() {
        val driver = AiTurnDriver(people, player, Dispatchers.Default) {}
        var shown = 0
        val log =
            runBlocking(Dispatchers.Default) {
                val running =
                    async {
                        driver.run(PlayLog.of(context, initial), { AnimationLevel.FULL }, pace = {
                            OtherTurnPace.STEP
                        }) { shown++ }
                    }
                while (!running.isCompleted) {
                    if (driver.awaitingNext.value) {
                        if (shown >= SKIP_AFTER) driver.skipToEnd() else driver.next()
                    }
                    delay(1)
                }
                running.await()
            }
        assertEquals(expected, log.actions)
    }

    @Test
    fun `fast animations wait half as long as full ones and none do not wait`() {
        val full = play(AnimationLevel.FULL).second
        val fast = play(AnimationLevel.FAST).second
        val none = play(AnimationLevel.NONE).second
        assertTrue(full.isNotEmpty() && full.all { it > 0 })
        assertEquals(full.map { it / 2 }, fast)
        assertEquals(emptyList(), none)
    }

    @Test
    fun `skipping to the end shows the rest at once and keeps the actions`() {
        val waits = ArrayList<Long>()
        var driver: AiTurnDriver? = null
        driver =
            AiTurnDriver(people, player, Dispatchers.Unconfined) { millis ->
                waits += millis
                if (waits.size == SKIP_AFTER) driver?.skipToEnd()
            }
        val log = runBlocking { driver.run(PlayLog.of(context, initial), { AnimationLevel.FULL }) {} }
        assertEquals(expected, log.actions)
        assertEquals(SKIP_AFTER, waits.size)
        assertNull(driver.activity.value)
        assertNull(driver.phaseStart)
    }

    @Test
    fun `each phase is worked out off the caller's thread`() {
        val threads = HashSet<String>()
        val counting = AiPlayer { c, s -> player.playPhase(c, s).also { threads += Thread.currentThread().name } }
        val executor = Executors.newSingleThreadExecutor { Thread(it, COMPUTE_THREAD) }
        try {
            val driver = AiTurnDriver(people, counting, executor.asCoroutineDispatcher()) {}
            runBlocking { driver.run(PlayLog.of(context, initial), { AnimationLevel.NONE }) {} }
        } finally {
            executor.shutdown()
        }
        assertTrue(threads.isNotEmpty() && threads.all { it.startsWith(COMPUTE_THREAD) }, "$threads")
    }

    @Test
    fun `a pause holds every action until it is lifted`() {
        val computed = CompletableDeferred<Unit>()
        val signalling = AiPlayer { c, s -> player.playPhase(c, s).also { computed.complete(Unit) } }
        val driver = AiTurnDriver(people, signalling, Dispatchers.Default) {}
        val steps = ArrayList<PlayLog>()
        driver.pause(true)
        runBlocking {
            val running = async { driver.run(PlayLog.of(context, initial), { AnimationLevel.FULL }) { steps += it } }
            computed.await()
            delay(PAUSE_CHECK_MILLIS)
            assertEquals(emptyList(), steps)
            assertNotNull(driver.activity.value)
            driver.pause(false)
            assertEquals(expected, running.await().actions)
        }
    }

    @Test
    fun `a game saved in the middle of the AI's turn goes on with the same actions`() {
        var driver: AiTurnDriver? = null
        var saved: String? = null
        var steps = 0
        driver =
            AiTurnDriver(people, player, Dispatchers.Unconfined) {}
        runBlocking {
            try {
                driver.run(PlayLog.of(context, initial), { AnimationLevel.FULL }) {
                    steps++
                    // Past the first phase, in the middle of the next one: the game is left there.
                    val phaseStart = assertNotNull(driver.phaseStart)
                    if (phaseStart.actions.isNotEmpty() && steps >= STOP_AFTER) {
                        saved = GameJson.encodeSavedGame(phaseStart.saved)
                        throw LeftTheGame()
                    }
                }
            } catch (_: LeftTheGame) {
                // The person left the game.
            }
        }
        val game = GameJson.decodeSavedGame(assertNotNull(saved))
        assertTrue(game.actions.isNotEmpty() && game.actions.last() is GameAction.EndPhase, "saved at a phase start")
        assertTrue(game.actions.size < expected.size)
        assertEquals(expected.subList(0, game.actions.size), game.actions)

        val resumed = PlayLog.of(context, game.initial, game.actions)
        val log =
            runBlocking {
                AiTurnDriver(
                    people,
                    player,
                    Dispatchers.Unconfined,
                ) {}.run(resumed, { AnimationLevel.FULL }) {}
            }
        assertEquals(expected, log.actions)
    }

    @Test
    fun `saving keeps the start of the phase in play and never of one already closed`() {
        val driver = AiTurnDriver(people, player, Dispatchers.Unconfined) {}
        var inPlay = 0
        var closed = 0
        runBlocking {
            driver.run(PlayLog.of(context, initial), { AnimationLevel.FULL }) { log ->
                val phaseStart = assertNotNull(driver.phaseStart)
                if (log.state.position == phaseStart.state.position) {
                    inPlay++
                    assertSame(phaseStart, driver.savable(log))
                } else {
                    closed++
                    assertSame(log, driver.savable(log))
                }
            }
        }
        assertTrue(inPlay > 0 && closed > 0, "in play $inPlay, closed $closed")
    }

    @Test
    fun `nothing is played when the active side is a person's`() {
        val driver = AiTurnDriver(setOf(aiSide), player, Dispatchers.Unconfined) {}
        val start = PlayLog.of(context, initial)
        var steps = 0
        val log = runBlocking { driver.run(start, { AnimationLevel.FULL }) { steps++ } }
        assertEquals(start, log)
        assertEquals(0, steps)
    }

    @Test
    fun `the summary counts the plays of the AI phase by phase`() {
        val marks = ArrayList<AiPhaseMark>()
        val driver = AiTurnDriver(people, player, Dispatchers.Unconfined) {}
        val log =
            runBlocking {
                driver.run(PlayLog.of(context, initial), { AnimationLevel.FULL }) {
                    driver.activity.value?.marks?.let {
                        marks.clear()
                        marks += it
                    }
                }
            }
        val plays = AiTurnSummary.of(log, marks, aiSide)
        val moved = plays.filterIsInstance<AiPlay.Moved>().sumOf { it.counters }
        val movers =
            expected
                .mapNotNull { (it as? GameAction.MoveCounter)?.counter ?: (it as? GameAction.Embark)?.counter }
                .distinct()
                .size
        assertTrue(moved >= movers, "moved $moved, movers $movers")
        assertTrue(plays.isNotEmpty())
        assertEquals(marks.map { it.phase }.distinct(), marks.map { it.phase })
    }

    @Test
    fun `the AI deploys its side in the initial deployment and stops at a person's`() {
        val fresh = GameEngine(context).start(SampleCampaign.SEED)
        val deployer = fresh.activeSide
        assertEquals(StandardRuleset.DEPLOYMENT, fresh.phase)
        val others = Side.entries.toSet() - deployer - Side.NEUTRAL
        val driver = AiTurnDriver(others, player, Dispatchers.Unconfined) {}
        val log = runBlocking { driver.run(PlayLog.of(context, fresh), { AnimationLevel.FULL }) {} }
        assertEquals(AiTurn.playTurn(player, context, fresh).actions, log.actions)
        assertTrue(log.actions.any { it is GameAction.PlaceCounter })
        assertTrue(log.state.activeSide in others, "stops at the deployment of a person's side")
        val waiting =
            log.state.counters.filter { (id, location) ->
                location is CounterLocation.PendingDeployment &&
                    context.counter(id)?.let { log.state.sideOfOrNull(it.nation) } == deployer
            }
        assertEquals(emptyMap(), waiting)
    }

    @Test
    fun `the AI places its reinforcements`() {
        val engine = GameEngine(context)
        var state = AutoDeployment.deploy(context, engine.start(SampleCampaign.SEED))
        // The first reinforcement phase after the first turn of a side with counters to place.
        while (!(
                state.turn > 1 &&
                    state.phase == StandardRuleset.REINFORCEMENTS &&
                    context.ruleset.placements(context, state).isNotEmpty()
            )
        ) {
            state = (engine.apply(state, GameAction.EndPhase(state.activeSide)) as ActionResult.Applied).state
        }
        val side = state.activeSide
        val others = Side.entries.toSet() - side - Side.NEUTRAL
        val driver = AiTurnDriver(others, player, Dispatchers.Unconfined) {}
        val log = runBlocking { driver.run(PlayLog.of(context, state), { AnimationLevel.FAST }) {} }
        assertEquals(AiTurn.playTurn(player, context, state).actions, log.actions)
        assertTrue(log.actions.any { it is GameAction.PlaceCounter && it.side == side })
    }

    @Test
    fun `an AI that fails leaves the game at the start of its phase and says so`() {
        val failing = AiPlayer { _, _ -> throw IllegalStateException("broken AI") }
        val driver = AiTurnDriver(people, failing, Dispatchers.Unconfined) {}
        val start = PlayLog.of(context, initial)
        val steps = ArrayList<PlayLog>()

        val log = runBlocking { driver.run(start, { AnimationLevel.NONE }) { steps += it } }

        assertSame(start, log)
        assertEquals(emptyList(), steps, "nothing of the phase reached the game")
        assertTrue(driver.failed.value)
        assertTrue(driver.stalled.value, "the person can close the phase by hand")
        assertNull(driver.activity.value)
        assertNull(driver.phaseStart)
        driver.dismissFailure()
        assertFalse(driver.failed.value)
    }

    @Test
    fun `a cancellation while the AI works is not taken for a failure`() {
        val cancelled = AiPlayer { _, _ -> throw CancellationException("left the game") }
        val driver = AiTurnDriver(people, cancelled, Dispatchers.Unconfined) {}

        assertFailsWith<CancellationException> {
            runBlocking { driver.run(PlayLog.of(context, initial), { AnimationLevel.NONE }) {} }
        }
        assertFalse(driver.failed.value)
    }

    @Test
    fun `after a stall closed by hand the driver goes on if the next phase is the AI's too`() {
        // An AI that plays nothing: it never closes its phase.
        val idle = AiPlayer { _, state -> AiPhase(emptyList(), emptyList(), state) }
        val driver = AiTurnDriver(people, idle, Dispatchers.Unconfined) {}
        val start = PlayLog.of(context, initial)
        runBlocking { driver.run(start, { AnimationLevel.NONE }) {} }
        assertTrue(driver.stalled.value)

        val closed = (start.apply(GameAction.EndPhase(aiSide)) as PlayLog.Step.Applied).log
        assertEquals(aiSide, closed.state.activeSide, "the next phase is the AI's too")

        assertTrue(driver.resumesAfter(closed.state))
        var persons = closed
        while (persons.state.activeSide == aiSide) {
            persons = (persons.apply(GameAction.EndPhase(aiSide)) as PlayLog.Step.Applied).log
        }
        assertFalse(driver.resumesAfter(persons.state), "a phase of a person starts nothing")
    }

    private fun play(level: AnimationLevel): Pair<PlayLog, List<Long>> {
        val waits = ArrayList<Long>()
        val driver = AiTurnDriver(people, player, Dispatchers.Unconfined) { waits += it }
        val log = runBlocking { driver.run(PlayLog.of(context, initial), { level }) {} }
        return log to waits
    }

    private class LeftTheGame : RuntimeException()

    private companion object {
        const val SKIP_AFTER = 3
        const val STOP_AFTER = 5
        const val COMPUTE_THREAD = "ai-compute"
        const val PAUSE_CHECK_MILLIS = 100L
    }
}

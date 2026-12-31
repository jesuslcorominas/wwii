package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.transport.Transport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PlayLogTest {
    private val game = RealGames.atMovement(RealGames.CLASSIC)
    private val context = game.first
    private val start = game.second

    private fun ownCounters(state: GameState): List<CounterId> =
        state.counters.entries
            .filter { (id, location) ->
                location is CounterLocation.OnMap &&
                    state.sideOfOrNull(context.counter(id)!!.nation) == state.activeSide
            }.map { it.key }
            .sortedBy { it.value }

    /** Up to [count] legal moves, one per counter in id order, each to the first hex it can reach. */
    private fun play(
        log: PlayLog,
        count: Int,
    ): PlayLog {
        var current = log
        for (id in ownCounters(log.state)) {
            if (current.undoable.size >= count) break
            val reach = Transport.reachable(context, current.state, id) ?: continue
            val hex = reach.destinations.keys.firstOrNull() ?: continue
            val step = current.apply(GameAction.MoveCounter(current.state.activeSide, id, reach.pathTo(hex)!!))
            if (step is PlayLog.Step.Applied) current = step.log
        }
        assertEquals(count, current.undoable.size, "found $count legal moves")
        return current
    }

    private fun encoded(state: GameState) = GameJson.encodeState(state)

    @Test
    fun undoingGivesTheStateOfReplayingTheRestOfThePhase() {
        val played = play(PlayLog.of(context, start), 6)

        var log = played
        for (k in 1..6) {
            log = log.undo()
            val kept = played.actions.dropLast(k)
            val replayed = assertIs<ReplayResult.Completed>(GameEngine(context).replay(start, kept)).state
            assertEquals(replayed, log.state, "after undoing $k")
            assertEquals(start.rng, log.state.rng, "moving rolls no die")
            assertEquals(kept, log.actions, "an undone action leaves the game")
        }
        assertEquals(encoded(start), encoded(log.state))
        assertFalse(log.canUndo)
        assertSame(log, log.undo(), "nothing left to undo")
    }

    @Test
    fun undoingAnInvasionTakesTheNationOutOfTheWarAgain() {
        val log = PlayLog.of(context, start)
        val (action, nation) = assertNotNull(invasion(context, start), "some move of turn 1 invades a nation")
        assertFalse(start.isAtWar(nation))

        val invaded = assertIs<PlayLog.Step.Applied>(log.apply(action))
        assertTrue(invaded.log.state.isAtWar(nation))

        val undone = invaded.log.undo()
        assertFalse(undone.state.isAtWar(nation))
        assertEquals(encoded(start), encoded(undone.state))
    }

    @Test
    fun closingThePhaseClosesTheUndo() {
        val played = play(PlayLog.of(context, start), 2)
        assertTrue(played.canUndo)

        val closed = assertIs<PlayLog.Step.Applied>(played.apply(GameAction.EndPhase(start.activeSide))).log

        assertFalse(closed.canUndo)
        assertTrue(closed.undoable.isEmpty())
        assertSame(closed, closed.undo())
        assertEquals(played.actions + GameAction.EndPhase(start.activeSide), closed.saved.actions)
    }

    @Test
    fun aLostTurnClosesTheUndo() {
        val played = play(PlayLog.of(context, start), 2)

        val lost = assertIs<PlayLog.Step.Applied>(played.apply(GameAction.LoseTurn(start.activeSide))).log

        assertFalse(lost.canUndo)
        assertSame(lost, lost.undo())
    }

    @Test
    fun aLostTurnClosesTheUndoAlsoWhenTheSameSidePlaysNextInAPhaseOfTheSameName() {
        val (context, start) = RealGames.atMovement(RealGames.ADVANCED)
        var before = PlayLog.of(context, start)
        var after = lose(before)
        while (after.state.activeSide != before.state.activeSide || after.state.phase != before.state.phase) {
            before = after
            after = lose(before)
        }

        assertEquals(before.state.turn + 1, after.state.turn)
        assertFalse(after.canUndo)
        assertTrue(after.undoable.isEmpty())
        val loaded = PlayLog.of(context, start, after.actions)
        assertEquals(after.state, loaded.state)
        assertFalse(loaded.canUndo)
        assertEquals(after.state, loaded.windowStart)
    }

    private fun lose(log: PlayLog) =
        assertIs<PlayLog.Step.Applied>(log.apply(GameAction.LoseTurn(log.state.activeSide))).log

    @Test
    fun aRejectedActionChangesNothing() {
        val log = PlayLog.of(context, start)
        val id = ownCounters(start).first()

        val step = log.apply(GameAction.MoveCounter(start.activeSide, id, listOf(start.locationOf(id).hex())))

        assertIs<PlayLog.Step.Rejected>(step)
        assertEquals(start, log.state)
        assertTrue(log.actions.isEmpty())
    }

    @Test
    fun aLogBuiltFromPlayedActionsCannotUndoThem() {
        val played = play(PlayLog.of(context, start), 3)

        val reopened = PlayLog.of(context, start, played.actions)

        assertEquals(played.state, reopened.state)
        assertFalse(reopened.canUndo)
        assertEquals(played.saved, reopened.saved)
    }

    @Test
    fun aPreviewKeepsNothing() {
        val log = PlayLog.of(context, start)
        val (action, _) = assertNotNull(invasion(context, start))

        assertIs<ActionResult.Applied>(log.preview(action))

        assertEquals(start, log.state)
        assertTrue(log.actions.isEmpty())
    }

    @Test
    fun eachActionKeepsWhatTheEngineToldOfIt() {
        val played = play(PlayLog.of(context, start), 3)
        val closed = (played.apply(GameAction.EndPhase(played.state.activeSide)) as PlayLog.Step.Applied).log

        assertEquals(closed.actions.size, closed.events.size)
        var state = start
        val engine = GameEngine(context)
        closed.actions.forEachIndexed { index, action ->
            val result = engine.apply(state, action) as ActionResult.Applied
            assertEquals(result.events, closed.events[index], "action $index")
            state = result.state
        }
    }

    @Test
    fun undoingTakesOutTheEventsOfTheUndoneAction() {
        val (action, nation) = assertNotNull(invasion(context, start))
        val invaded = (PlayLog.of(context, start).apply(action) as PlayLog.Step.Applied).log
        assertTrue(
            invaded.events
                .single()
                .filterIsInstance<DiplomacyEvent.NationEnteredWar>()
                .any { it.nation == nation },
        )

        val undone = invaded.undo()

        assertTrue(undone.events.isEmpty())
    }

    @Test
    fun aLogBuiltFromPlayedActionsHasTheirEvents() {
        val played = play(PlayLog.of(context, start), 4)

        val rebuilt = PlayLog.of(context, start, played.actions)

        assertEquals(played.events, rebuilt.events)
    }

    private fun CounterLocation?.hex() = (this as CounterLocation.OnMap).hex

    companion object {
        /** A move of the active side that brings a nation into the war, and that nation. */
        fun invasion(
            context: GameContext,
            state: GameState,
        ): Pair<GameAction, NationId>? {
            val engine = GameEngine(context)
            val side = state.activeSide
            for ((id, reach) in Movement.reachableForSide(context, state, side)) {
                for (hex in reach.destinations.keys) {
                    val action = GameAction.MoveCounter(side, id, reach.pathTo(hex)!!)
                    val result = engine.apply(state, action) as? ActionResult.Applied ?: continue
                    val entered = result.events.filterIsInstance<DiplomacyEvent.NationEnteredWar>().firstOrNull()
                    if (entered != null) return action to entered.nation
                }
            }
            return null
        }
    }
}

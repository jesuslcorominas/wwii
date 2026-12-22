package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.PhasedTurnSequence
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.setup.TurnPeriod
import com.jesuslcorominas.mesademando.core.setup.YearMonth
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.play.MoveOptions
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.PlayLogTest
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The models of the HUD on a real game of Europe 1939, as the new game screen starts it. */
class HudModelsTest {
    private val session: GameSession by lazy {
        NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 21)
    }
    private val context get() = session.context
    private val start: PlayLog by lazy {
        PlayLog.of(context, AutoDeployment.deploy(context, session.initialState))
    }

    private fun hud(log: PlayLog) = HudModel.of(context, log.state, session.sides, session.yourSides)

    private fun advanced(log: PlayLog): PlayLog = assertIs<PhaseAdvance.Outcome.Advanced>(PhaseAdvance.advance(log)).log

    /** [log] advanced until its phase is the one of the log's undo (movement). */
    private fun atMovement(log: PlayLog): PlayLog {
        var current = log
        while (current.state.phase != current.undoablePhase) current = advanced(current)
        return current
    }

    @Test
    fun theBarOfTheFirstTurnShowsItsMonthsSideAndPhases() {
        val hud = hud(start)

        assertEquals(1, hud.turn)
        assertEquals(context.setup.lastTurn, hud.lastTurn)
        assertEquals(TurnPeriod(YearMonth(1939, 9), YearMonth(1939, 12)), hud.period)
        assertEquals(start.state.activeSide, hud.activeSide)
        assertEquals(start.state.activeSide in session.yourSides, hud.yours)
        val phases = context.ruleset.turnSequence.phasesOf(1)
        assertEquals(phases.filterNot(context.ruleset::closesItself), hud.phases.map { it.phase })
        assertTrue(hud.phases.size < phases.size, "the phase that closes itself is not listed")
        assertEquals(PhaseStatus.ACTIVE, hud.phases.single { it.phase == start.state.phase }.status)
        assertEquals(session.sides, hud.counters.map { it.side })
        hud.counters.forEach {
            assertEquals(Victory.countersInPlay(context, start.state, listOf(it.side)), it.counters)
        }
    }

    @Test
    fun donePhasesAreMarkedAndTheLastPlayedOneEndsTheTurn() {
        var log = start
        val visible = hud(log).phases.map { it.phase }
        for ((index, phase) in visible.withIndex()) {
            assertEquals(phase, log.state.phase)
            val steps = hud(log).phases
            assertTrue(steps.take(index).all { it.status == PhaseStatus.DONE })
            assertTrue(steps.drop(index + 1).all { it.status == PhaseStatus.TO_COME })
            val expected = visible.getOrNull(index + 1)?.let { NextStop.Phase(it) } ?: NextStop.EndOfTurn
            assertEquals(expected, PhaseAdvance.nextStop(context, log.state))
            if (index < visible.lastIndex) log = advanced(log)
        }
    }

    @Test
    fun endingTheTurnClosesThePhasesThatCloseThemselvesAndStopsAtTheNextSide() {
        var log = start
        val side = log.state.activeSide
        repeat(hud(log).phases.size) { log = advanced(log) }

        assertFalse(context.ruleset.closesItself(log.state.phase))
        assertTrue(log.state.activeSide != side || log.state.turn == 2)
        val closings = log.actions.filterIsInstance<GameAction.EndPhase>().size
        assertEquals(
            context.ruleset.turnSequence
                .phasesOf(1)
                .size,
            closings,
            "every phase closed with an action",
        )
    }

    @Test
    fun unmovedCountersAreCountedOnlyInTheMovementPhase() {
        if (start.state.phase != start.undoablePhase) assertEquals(0, PhaseAdvance.unmovedCounters(start))
        val moving = atMovement(start)
        val before = PhaseAdvance.unmovedCounters(moving)
        assertTrue(before > 0)

        val state = moving.state
        val (id, reach) =
            Movement.reachableForSide(context, state, state.activeSide).entries.first {
                it.value.destinations.isNotEmpty()
            }
        val hex = reach.destinations.keys.first()
        val moved =
            assertIs<PlayLog.Step.Applied>(
                moving.apply(GameAction.MoveCounter(state.activeSide, id, reach.pathTo(hex)!!)),
            ).log

        assertEquals(before - 1, PhaseAdvance.unmovedCounters(moved))
        assertEquals(0, PhaseAdvance.unmovedCounters(advanced(moved)))
    }

    @Test
    fun countersWithNoLegalMoveAreNotPending() {
        val moving = atMovement(start)
        // The data may already leave some counter with nothing to do: only the others are pending.
        val pending = own(moving) - stuck(moving).toSet()
        assertEquals(pending.size, PhaseAdvance.unmovedCounters(moving))
        // A counter of the active side that can act, taken to an empty land hex where it has nothing to do.
        val counter = pending.first()
        val stranded =
            context.map.hexes
                .asSequence()
                .filter { it.terrain == Terrain.LAND && moving.state.countersAt(it.coord).isEmpty() }
                .map { moving.state.withCounter(counter, CounterLocation.OnMap(it.coord)) }
                .first { !MoveOptions.canAct(context, it, counter) }

        assertEquals(pending.size - 1, PhaseAdvance.unmovedCounters(PlayLog.of(context, stranded)))
    }

    /** Counters of the active side of [log] on the board. */
    private fun own(log: PlayLog) =
        log.state.counters
            .filter { (id, location) ->
                location is CounterLocation.OnMap &&
                    log.state.sideOfOrNull(context.counter(id)!!.nation) == log.state.activeSide
            }.keys

    /** Counters of the active side of [log] on the board with no legal move. */
    private fun stuck(log: PlayLog) = own(log).filterNot { MoveOptions.canAct(context, log.state, it) }

    @Test
    fun theDeploymentIsNamedByItsTurnNotTurnZero() {
        val deploying = HudModel.of(context, session.initialState, session.sides, session.yourSides)

        assertEquals(PhasedTurnSequence.DEPLOYMENT_TURN, deploying.turn)
        assertTrue(deploying.isDeployment)
        assertFalse(hud(start).isDeployment)
    }

    @Test
    fun theLogTellsTheNewTurnFirstAndTheWarEntriesOfAMove() {
        var log = start
        while (log.state.turn == 1 && !log.state.isOver) log = advanced(log)

        val turns = EventLog.of(log)
        assertEquals(2, turns.first().turn)
        val began = turns.first().entries.last()
        assertIs<LogEntry.TurnBegan>(began)
        assertEquals(log.state.turnOrder, began.order)
        val turnStarts =
            log.events
                .flatten()
                .filterIsInstance<EngineEvent.TurnStarted>()
                .size
        assertEquals(turnStarts, turns.flatMap { it.entries }.filterIsInstance<LogEntry.TurnBegan>().size)
    }

    @Test
    fun anUndoneInvasionLeavesTheLog() {
        val moving = atMovement(start)
        val (action, nation) = assertNotNull(PlayLogTest.invasion(context, moving.state))
        val invaded = assertIs<PlayLog.Step.Applied>(moving.apply(action)).log
        assertTrue(invaded.events.last().any { it is DiplomacyEvent.NationEnteredWar })

        val entry =
            EventLog
                .of(invaded)
                .first()
                .entries
                .first()
        assertIs<LogEntry.EnteredWar>(entry)
        assertEquals(nation, entry.nation)
        assertEquals(EventLog.of(moving), EventLog.of(invaded.undo()))
    }

    @Test
    fun theDetailOfAnObjectiveCityReadsTheMapAndTheState() {
        val state = start.state
        val city = Victory.objectiveCities(context, state).first()
        val hex = assertNotNull(context.map.cityHex(city))

        val detail = assertNotNull(HexDetail.of(context, state, hex))

        assertEquals(city, detail.city?.id)
        assertTrue(detail.objective)
        assertTrue(detail.airport)
        assertEquals(Terrain.LAND, detail.terrain)
        assertEquals(context.map.territoryAt(hex), detail.territory)
        assertEquals(state.ownerOf(city), detail.cityOwner)
        assertEquals(state.countersAt(hex), detail.counters.map { it.counter })
        detail.counters.forEach {
            assertEquals(state.rules.movement.factorOf(it.type), it.movement)
            assertEquals(state.rules.combat.factorOf(it.type), it.combat)
        }
    }

    @Test
    fun aSeaHexHasNoTerritoryNorCity() {
        val sea = context.map.hexes.first { it.terrain == Terrain.SEA }

        val detail = assertNotNull(HexDetail.of(context, start.state, sea.coord))

        assertNull(detail.territory)
        assertNull(detail.city)
        assertFalse(detail.objective)
    }

    @Test
    fun objectivesAreTheOnesThatDecideTheGame() {
        val state = start.state

        val summary = ObjectivesSummary.of(context, state, session.sides)

        assertEquals(Victory.objectiveCities(context, state).size, summary.total)
        assertEquals(Victory.breakdown(context, state, session.sides).map { it.side }, summary.sides.map { it.side })
        Victory.breakdown(context, state, session.sides).zip(summary.sides).forEach { (share, side) ->
            assertEquals(share.objectiveCities, side.objectiveCities)
            assertEquals(share.countersInPlay, side.countersInPlay)
            assertEquals(share.objectiveCities, side.cities.size)
        }
        assertEquals(context.setup.lastTurn, summary.lastTurn)
    }
}

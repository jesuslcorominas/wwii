package com.jesuslcorominas.mesademando.ui.game.hotseat

import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HandoffTest {
    private val library = GameLibrary.of(TestData.documents())
    private val sides = library.setups.first().sides

    private fun session(vararg seats: Seat): GameSession =
        sides
            .zip(seats)
            .fold(NewGameModel.initial(library)) { model, (side, seat) -> model.selectSeat(side, seat) }
            .start(seed = 11)

    /** The states of the game from its start, through the deployment and every phase of [turns] turns. */
    private fun states(
        session: GameSession,
        turns: Int = 2,
    ): List<GameState> {
        val start = PlayLog.of(session.context, session.initialState)
        val deployed = PlayLog.of(session.context, AutoDeployment.deploy(session.context, session.initialState))
        val played = mutableListOf(start.state, deployed.state)
        var log = deployed
        while (log.state.turn <= turns && !log.state.isOver) {
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
            played += log.state
        }
        return played
    }

    /** Plays [states] in order, the next player taking the device each time it is handed over; who took it, when. */
    private fun handoffs(
        session: GameSession,
        states: List<GameState>,
    ): List<Pair<Int, PlayerId>> {
        var holder: PlayerId? = null
        return states.mapIndexedNotNull { index, state ->
            Handoff.due(session, state, holder)?.let { next ->
                holder = next
                index to next
            }
        }
    }

    @Test
    fun oneHumanAgainstTheAiNeverPassesTheDevice() {
        val session = session(Seat.YOU, Seat.AI, Seat.AI)
        val states = states(session)
        // Not when the game starts or is loaded (nobody holds the device yet), nor at any later phase.
        states.forEach { state ->
            assertNull(Handoff.due(session, state, holder = null))
            assertNull(Handoff.due(session, state, holder = GameSession.YOU))
        }
        assertTrue(handoffs(session, states).isEmpty())
    }

    @Test
    fun onePersonPlayingEverySideNeverPassesTheDevice() {
        val session = session(Seat.YOU, Seat.YOU, Seat.YOU)
        assertTrue(states(session).all { Handoff.due(session, it, holder = null) == null })
    }

    @Test
    fun theDeviceGoesToEachPersonWhenTheTurnReachesThem() {
        val first = GameSession.playerId(1)
        val second = GameSession.playerId(2)
        val session = session(Seat.Player(1), Seat.Player(2), Seat.AI)
        val states = states(session)
        val players = states.map { session.seats.activePlayer(it) }

        // When the game opens, the player of the active side takes it before seeing the board.
        val handoffs = handoffs(session, states)
        assertEquals(0 to players.first(), handoffs.first())

        // Then only when the turn reaches the other person: never between phases of one side, never for the AI.
        val people = players.filter { it != GameSession.AI }
        val runs = people.zipWithNext().count { (a, b) -> a != b } + 1
        assertEquals(runs, handoffs.size)
        handoffs.forEach { (index, player) -> assertEquals(players[index], player) }
        handoffs.zipWithNext().forEach { (a, b) -> assertTrue(a.second != b.second) }
        assertTrue(handoffs.any { it.second == first } && handoffs.any { it.second == second })

        // Each handoff happens at the first phase of that person after another one (the AI may come between).
        handoffs.drop(1).forEach { (index, player) ->
            val before = players.subList(0, index).last { it != GameSession.AI }
            assertTrue(before != player)
        }
    }

    @Test
    fun oneSeatWithTwoSidesKeepsTheDeviceBetweenThem() {
        val second = GameSession.playerId(2)
        val session = session(Seat.Player(1), Seat.Player(2), Seat.Player(2))
        val states = states(session)
        val handoffs = handoffs(session, states)
        handoffs.forEach { (index, _) ->
            if (index == 0) return@forEach
            // Never handed over from one side of the second player to another of theirs.
            val before = session.seats.activePlayer(states[index - 1])
            assertTrue(before != session.seats.activePlayer(states[index]))
        }
        val sidesOfSecond = session.seats.sidesOf(second)
        val switches =
            states.zipWithNext().count { (a, b) ->
                a.activeSide != b.activeSide && a.activeSide in sidesOfSecond && b.activeSide in sidesOfSecond
            }
        assertTrue(switches > 0, "The game goes from one side of the second player to the other")
    }
}

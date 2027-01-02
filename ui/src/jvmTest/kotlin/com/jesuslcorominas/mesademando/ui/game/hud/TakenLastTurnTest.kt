package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.conquest.ConquestEvent
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.saves.InMemorySaveStorage
import com.jesuslcorominas.mesademando.ui.saves.LoadOutcome
import com.jesuslcorominas.mesademando.ui.saves.SaveOutcome
import com.jesuslcorominas.mesademando.ui.saves.SavedGames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** The cities the end of the game says were taken in the last turn. */
class TakenLastTurnTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session = NewGameModel.initial(library).start(seed = 5)
    private val context = session.context
    private val start: GameState = AutoDeployment.start(context, seed = 5)
    private val winner: Side = session.sides.first()

    private fun nationOf(
        side: Side,
        state: GameState = start,
    ): NationId =
        context.catalog.nations
            .map { it.id }
            .first { state.sideOfOrNull(it) == side && state.isAtWar(it) }

    private val own = nationOf(winner)
    private val enemy = nationOf(session.sides[1])
    private val cities: List<CityId> =
        start.cityOwners
            .filterValues { it == enemy }
            .keys
            .take(2)

    private fun won(owners: Map<CityId, NationId>) =
        start.copy(
            cityOwners = start.cityOwners + owners,
            result = GameResult.Won(listOf(winner), VictoryReason.SURRENDER, 2),
        )

    private fun taken(
        city: CityId,
        by: NationId = own,
        from: NationId = enemy,
    ) = ConquestEvent.CityCaptured(city, from, by)

    private val lastTurn = EngineEvent.TurnStarted(2, emptyList(), emptyList())

    @Test
    fun onlyTheCitiesOfTheLastTurnCount() {
        val events = listOf(listOf(taken(cities[0])), listOf(lastTurn), listOf(taken(cities[1])))

        assertEquals(listOf(cities[1]), EventLog.takenLastTurn(events, won(cities.associateWith { own })))
    }

    @Test
    fun aCityTakenAndLostInTheSameTurnDoesNotCount() {
        val events =
            listOf(listOf(lastTurn, taken(cities[0]), taken(cities[1]), taken(cities[0], by = enemy, from = own)))

        assertEquals(listOf(cities[1]), EventLog.takenLastTurn(events, won(mapOf(cities[1] to own))))
    }

    @Test
    fun aCityTakenTwiceIsToldOnce() {
        val events =
            listOf(listOf(lastTurn, taken(cities[0]), taken(cities[0], by = enemy, from = own), taken(cities[0])))

        assertEquals(listOf(cities[0]), EventLog.takenLastTurn(events, won(mapOf(cities[0] to own))))
    }

    @Test
    fun withoutAWinnerOrWithoutEventsThereAreNone() {
        val events = listOf(listOf(lastTurn, taken(cities[0])))

        assertEquals(emptyList(), EventLog.takenLastTurn(events, start))
        assertEquals(emptyList(), EventLog.takenLastTurn(emptyList(), won(cities.associateWith { own })))
    }

    /** The enemies have no counters and one of the winner stands on an enemy city: the turn gives it and the game. */
    @Test
    fun aLoadedGameTellsTheSameAsTheOneThatWasSaved() {
        val soldier =
            start.counters.keys.first { id ->
                context.counter(id)!!.let { it.nation == own && it.type == CounterType.LAND }
            }
        val city = cities.first()
        val initial =
            start.copy(
                counters =
                    start.counters.mapValues { (id, _) ->
                        if (id == soldier) {
                            CounterLocation.OnMap(context.map.cityHex(city)!!)
                        } else {
                            CounterLocation.Eliminated
                        }
                    },
            )
        var log = PlayLog.of(context, initial)
        while (log.state.result == null) {
            log = assertIs<PlayLog.Step.Applied>(log.apply(GameAction.EndPhase(log.state.activeSide))).log
        }
        assertEquals(listOf(city), EventLog.takenLastTurn(log))

        val saves = SavedGames(InMemorySaveStorage())
        val id = saves.newId()
        assertIs<SaveOutcome.Saved>(saves.save(id, session, log.saved, log.state))
        val loaded = assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game.log
        assertNotNull(loaded.state.result)
        assertEquals(listOf(city), EventLog.takenLastTurn(loaded))
    }
}

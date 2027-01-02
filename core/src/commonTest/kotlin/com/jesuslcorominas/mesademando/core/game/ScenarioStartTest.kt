package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TestMaps
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementEvent
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import com.jesuslcorominas.mesademando.core.transport.Transport
import com.jesuslcorominas.mesademando.core.victory.Victory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * How a scenario starts and what it brings: cities, nations and counters as the scenario says, on the test map
 * with the scaled test rules (AA and CC enter the war in turn 3; axis plays before the western allies).
 */
class ScenarioStartTest {
    private val catalog = TestCatalogs.valid()
    private val aa = NationId("AA")
    private val bb = NationId("BB")
    private val cc = NationId("CC")
    private val ccCounters = listOf("CC-L01", "CC-N01", "CC-N02").map(::CounterId)

    private fun engine(
        firstTurn: Int = 4,
        nationStatus: String = "",
        reinforcements: String = "",
    ): GameEngine {
        val setup =
            SetupJson.decode(
                """
                {
                  "formatVersion": 2, "id": "test-scenario", "name": "Test scenario", "catalog": "test-small",
                  "firstTurn": $firstTurn, "lastTurn": 5,
                  "region": ["AA", "BB"], "nations": ["AA", "BB"],
                  "cityOwners": { "bravo-port": "AA" },
                  "nationStatus": [ $nationStatus ],
                  "deployment": [
                    { "nation": "AA", "territory": "AA", "land": 2 },
                    { "nation": "BB", "territory": "BB", "land": 1 }
                  ],
                  "reinforcements": [ $reinforcements ], "specials": []
                }
                """,
                catalog,
            )
        return GameEngine(GameContext(TestMaps.valid(), catalog, setup, StandardRuleset(TestRulesets.scaled().config)))
    }

    /** Ends every phase from [state] until the game ends, with every event emitted. */
    private fun playToTheEnd(
        engine: GameEngine,
        state: GameState,
    ): Pair<GameState, List<GameEvent>> {
        var current = state
        val events = mutableListOf<GameEvent>()
        while (!current.isOver) {
            val result = assertIs<ActionResult.Applied>(engine.apply(current, GameAction.EndPhase(current.activeSide)))
            current = result.state
            events += result.events
        }
        return current to events
    }

    /** Ends every phase from [state] until [turn] starts. */
    private fun playUntil(
        engine: GameEngine,
        state: GameState,
        turn: Int,
    ): Pair<GameState, List<GameEvent>> {
        var current = state
        val events = mutableListOf<GameEvent>()
        while (current.turn < turn) {
            val result = assertIs<ActionResult.Applied>(engine.apply(current, GameAction.EndPhase(current.activeSide)))
            current = result.state
            events += result.events
        }
        return current to events
    }

    @Test
    fun citiesStartWithTheOwnersOfTheScenarioAndOnlyThoseOfTheAreaHaveOne() {
        val state = engine().start(seed = 1)

        assertEquals(aa, state.ownerOf(CityId("bravo-port")))
        assertEquals(aa, state.ownerOf(CityId("alfa-city")))
        assertEquals(bb, state.ownerOf(CityId("bravo-city")))
        assertNull(state.ownerOf(CityId("colony-town")))
    }

    @Test
    fun aNationStartsWithTheStatusOfTheScenario() {
        val state = engine(nationStatus = """{ "nation": "BB", "side": "western_allies", "atWar": false }""").start(1)

        assertEquals(NationStatus(Side.WESTERN_ALLIES, atWar = false), state.nations[bb])
    }

    @Test
    fun anEntryDueBeforeTheFirstTurnIsPartOfTheStart() {
        val engine = engine(firstTurn = 4)
        val start = engine.start(seed = 1)
        val (turn4, events) = playUntil(engine, engine.withDeploymentPlaced(start), 4)

        assertTrue(start.isAtWar(aa))
        assertTrue(turn4.isAtWar(aa))
        assertEquals(emptyList(), events.filterIsInstance<DiplomacyEvent.NationEnteredWar>())
    }

    @Test
    fun aNationTheScenarioStartsOutOfTheWarStaysOutDespiteAnEntryDueBefore() {
        val engine = engine(nationStatus = """{ "nation": "AA", "side": "axis", "atWar": false }""")
        val (turn4, events) = playUntil(engine, engine.startPlaced(seed = 1), 4)

        assertFalse(turn4.isAtWar(aa))
        assertEquals(emptyList(), events.filterIsInstance<DiplomacyEvent.NationEnteredWar>())
    }

    @Test
    fun anEntryDueInTheFirstTurnIsMadeWhenItStarts() {
        val engine = engine(firstTurn = 3)
        val start = engine.startPlaced(seed = 1)
        val (turn3, events) = playUntil(engine, start, 3)

        assertFalse(start.isAtWar(aa))
        assertTrue(turn3.isAtWar(aa))
        assertEquals(listOf(aa), events.filterIsInstance<DiplomacyEvent.NationEnteredWar>().map { it.nation })
    }

    @Test
    fun theCampaignStartsAsTheCatalogAndTheRulesSay() {
        val state = TestGames.engine().start(seed = 1)

        assertEquals(NationStatus(Side.AXIS, atWar = true), state.nations[aa])
        assertEquals(NationStatus(Side.WESTERN_ALLIES, atWar = false), state.nations[cc])
    }

    @Test
    fun theCountersOfInactiveNationsStartOutOfTheGame() {
        val state = engine().start(seed = 1)

        for (id in ccCounters) assertEquals(CounterLocation.Eliminated, state.locationOf(id))
    }

    @Test
    fun theCountersOfInactiveNationsHaveNoEffectOnTheGame() {
        val engine = engine(reinforcements = """{ "turn": 5, "nation": "BB", "land": 1 }""")
        val context = engine.context
        val start = engine.startPlaced(seed = 1)

        // Nothing counts them: neither the counters in play nor those to come of their side.
        assertEquals(1, Victory.countersInPlay(context, start, listOf(Side.WESTERN_ALLIES)))
        assertTrue(Victory.hasCountersToCome(context, start, listOf(Side.WESTERN_ALLIES)))

        // They never come back, and no event names them: the losses shown to the players come from events.
        val (end, events) = playToTheEnd(engine, start)
        for (id in ccCounters) assertEquals(CounterLocation.Eliminated, end.locationOf(id))
        assertTrue(events.none { event -> ccCounters.any { it.value in event.toString() } }, "$events")
        assertTrue(
            events.filterIsInstance<ReinforcementEvent>().none { event ->
                ccCounters.any { it.value in event.toString() }
            },
        )
    }

    @Test
    fun aReinforcementOfTheFirstTurnArrivesInIt() {
        val engine = engine(reinforcements = """{ "turn": 4, "nation": "AA", "land": 1 }""")
        val (turn4, _) = playUntil(engine, engine.startPlaced(seed = 1), 4)

        assertEquals(StandardRuleset.REINFORCEMENTS, turn4.phase)
        assertEquals(Side.AXIS, turn4.activeSide)
        assertEquals(
            1,
            engine.context.ruleset
                .placements(engine.context, turn4)
                .size,
        )
    }

    @Test
    fun nothingIsPlacedOrMovedOutsideTheArea() {
        val engine = engine()
        val start = engine.start(seed = 1)
        val counter =
            start.counters.entries
                .first { it.value is CounterLocation.PendingDeployment }
                .key
        val outside = HexCoord(2, 3)

        val placed = engine.apply(start, GameAction.PlaceCounter(Side.AXIS, counter, outside))
        assertEquals(ActionResult.Rejected(EngineRejection.HexNotOnMap(outside)), placed)

        val moved = engine.apply(start, GameAction.MoveCounter(Side.AXIS, counter, listOf(outside)))
        assertEquals(ActionResult.Rejected(EngineRejection.HexNotOnMap(outside)), moved)
    }

    @Test
    fun theGameEndsAfterTheLastTurnOfTheScenario() {
        val engine = engine()
        val (end, _) = playToTheEnd(engine, engine.startPlaced(seed = 1))

        assertTrue(end.turn <= 5)
    }

    @Test
    fun aMoveByStagesStaysInTheArea() {
        val engine = engine()
        val context = engine.context
        val placed = engine.startPlaced(seed = 1)
        val state =
            placed.copy(
                position = TurnPosition(4, Side.AXIS, StandardRuleset.MOVEMENT),
                turnOrder = listOf(Side.AXIS, Side.WESTERN_ALLIES),
            )
        val counter =
            state.counters.entries
                .first { (id, location) -> location is CounterLocation.OnMap && context.counter(id)?.nation == aa }
                .key

        val reach = assertNotNull(Transport.reachable(context, state, counter))
        assertTrue(reach.destinations.keys.all { it in context.map })
        val stage = reach.destinations.keys.first()
        val fromStage = assertNotNull(Transport.reachableVia(context, state, counter, listOf(stage)))
        assertTrue(fromStage.destinations.keys.all { it in context.map }, "${fromStage.destinations.keys}")

        // A stage outside the area is no stage: the whole map has the hex, the game does not.
        val outside = HexCoord(2, 3)
        assertTrue(outside in context.fullMap && outside !in context.map)
        assertNull(Transport.reachableVia(context, state, counter, listOf(outside)))
        assertNull(Movement.reachableVia(context, state, counter, listOf(outside)))
    }
}

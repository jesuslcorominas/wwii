package com.jesuslcorominas.mesademando.core.reinforcement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.withDeploymentPlaced
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Deployment and reinforcements on the real Europe 1939 data with both presets: legal and illegal placements
 * in each situation (free, invaded, allied, conquered, neutral and enemy territory, occupied hexes, land, air
 * and sea), lost reinforcements, conquered and liberated nations, the United States, the specials of the
 * advanced preset and the turns past the last one.
 */
class Europe1939ReinforcementTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private val classic = Europe1939Rulesets.classic
    private val advanced = Europe1939Rulesets.advanced

    private val deu = NationId("DEU")
    private val fra = NationId("FRA")
    private val gbr = NationId("GBR")
    private val sun = NationId("SUN")
    private val usa = NationId("USA")
    private val esp = NationId("ESP")
    private val rou = NationId("ROU")

    private fun context(preset: RulesPreset) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    private fun engine(preset: RulesPreset) = GameEngine(context(preset))

    private fun counter(
        nation: NationId,
        type: CounterType,
        number: Int,
    ) = CounterId.of(nation, type, number)

    private fun land(
        nation: NationId,
        number: Int,
    ) = counter(nation, CounterType.LAND, number)

    private fun landHexes(territory: String) =
        map.hexesOf(TerritoryId(territory)).filter { map.hex(it)?.terrain == Terrain.LAND }.sorted()

    private fun cityHex(city: String) = requireNotNull(map.cityHex(CityId(city)))

    private fun citiesOf(territory: String) =
        map.hexesOf(TerritoryId(territory)).mapNotNull { map.hex(it)?.city?.id }.sortedBy { it.value }

    /** A sea hex next to land of [territory]. */
    private fun coastOf(territory: String): HexCoord =
        landHexes(territory)
            .flatMap { it.neighbors() }
            .filter { map.hex(it)?.terrain == Terrain.SEA }
            .sorted()
            .first()

    /** The deployment placed and the game moved to the reinforcement phase of [side] in [turn]. */
    private fun reinforcing(
        preset: RulesPreset,
        turn: Int,
        side: Side,
    ): GameState {
        val engine = engine(preset)
        val placed = engine.withDeploymentPlaced(engine.start(seed = 1939))
        val order =
            preset.config.turnOrder
                .ruleFor(turn)
                .sides
        return placed.copy(position = TurnPosition(turn, side, StandardRuleset.REINFORCEMENTS), turnOrder = order)
    }

    private fun place(
        preset: RulesPreset,
        state: GameState,
        counter: CounterId,
        hex: HexCoord,
        side: Side = state.activeSide,
    ) = engine(preset).apply(state, GameAction.PlaceCounter(side, counter, hex))

    private fun assertPlaced(
        result: ActionResult,
        counter: CounterId,
        hex: HexCoord,
        message: String,
    ) {
        val applied = assertIs<ActionResult.Applied>(result, message)
        assertEquals(CounterLocation.OnMap(hex), applied.state.locationOf(counter), message)
        assertEquals(listOf(ReinforcementEvent.CounterPlaced(counter, hex)), applied.events, message)
    }

    private fun assertIllegal(
        result: ActionResult,
        counter: CounterId,
        hex: HexCoord,
        message: String,
    ) = assertEquals(ActionResult.Rejected(ReinforcementRejection.IllegalHex(counter, hex)), result, message)

    // Deployment.

    @Test
    fun aLandCounterDeploysOnTheLandOfItsTerritoryOnly() {
        for (preset in Europe1939Rulesets.all) {
            val start = engine(preset).start(seed = 1939)
            val berlin = cityHex("berlin")
            assertPlaced(place(preset, start, land(deu, 1), berlin), land(deu, 1), berlin, preset.id)
            assertIllegal(place(preset, start, land(deu, 1), cityHex("rome")), land(deu, 1), cityHex("rome"), preset.id)
            assertIllegal(place(preset, start, land(deu, 1), coastOf("DEU")), land(deu, 1), coastOf("DEU"), preset.id)
            assertIllegal(
                place(preset, start, land(deu, 1), cityHex("paris")),
                land(deu, 1),
                cityHex("paris"),
                preset.id,
            )
        }
    }

    @Test
    fun anAirCounterDeploysOnAnAirportAndANavalCounterOnTheCoast() {
        val start = engine(classic).start(seed = 1939)
        val air = counter(deu, CounterType.AIR, 1)
        val naval = counter(deu, CounterType.NAVAL, 1)
        val noAirport = landHexes("DEU").first { map.hex(it)?.hasAirport == false }
        val inland = landHexes("DEU").first { !map.isCoastal(it) }
        val openSea =
            map.hexes
                .first {
                    it.terrain == Terrain.SEA &&
                        map.neighborsInMap(it.coord).none { n ->
                            n.isLand
                        }
                }.coord

        assertPlaced(place(classic, start, air, cityHex("berlin")), air, cityHex("berlin"), "air on a city")
        assertIllegal(place(classic, start, air, noAirport), air, noAirport, "air off an airport")
        assertPlaced(place(classic, start, naval, coastOf("DEU")), naval, coastOf("DEU"), "naval on the coast")
        assertIllegal(place(classic, start, naval, inland), naval, inland, "naval on land")
        assertIllegal(place(classic, start, naval, openSea), naval, openSea, "naval far from the coast")
    }

    @Test
    fun alliesDeployInTheirOwnTerritoryWhereverItIs() {
        val start = engine(classic).start(seed = 1939)
        // Italy deploys in Libya and Albania besides the homeland; the counter of Libya goes there only.
        val libyan =
            start.counters.entries
                .first { (id, location) ->
                    location == CounterLocation.PendingDeployment(TerritoryId("ITA-LBY")) &&
                        catalog.counters.first { it.id == id }.type == CounterType.LAND
                }.key
        val tripoli = cityHex("tripoli")
        assertPlaced(place(classic, start, libyan, tripoli), libyan, tripoli, "libyan counter in Libya")
        assertIllegal(
            place(classic, start, libyan, cityHex("rome")),
            libyan,
            cityHex("rome"),
            "libyan counter in Italy",
        )
    }

    @Test
    fun aCounterCanOnlyBePlacedWhenItWaitsAndInAPlacementPhase() {
        val start = engine(classic).start(seed = 1939)
        val reserve = land(deu, 13)
        assertEquals(CounterLocation.Reserve, start.locationOf(reserve))
        assertEquals(
            ActionResult.Rejected(ReinforcementRejection.NotPlaceable(reserve)),
            place(classic, start, reserve, cityHex("berlin")),
        )
        val moving =
            start.copy(
                position = TurnPosition(1, Side.AXIS, StandardRuleset.MOVEMENT),
                turnOrder =
                    classic.config.turnOrder
                        .ruleFor(1)
                        .sides,
            )
        assertEquals(
            ActionResult.Rejected(ReinforcementRejection.NotPlacementPhase(StandardRuleset.MOVEMENT)),
            place(classic, moving, land(deu, 1), cityHex("berlin")),
        )
        assertEquals(
            ActionResult.Rejected(EngineRejection.NotOwnCounter(land(fra, 1), Side.AXIS)),
            place(classic, start, land(fra, 1), cityHex("paris"), Side.AXIS),
        )
    }

    @Test
    fun theDeploymentDoesNotCloseWhileACounterCanStillBePlaced() {
        for (preset in Europe1939Rulesets.all) {
            val engine = engine(preset)
            val start = engine.start(seed = 1939)
            val rejected =
                assertIs<ActionResult.Rejected>(engine.apply(start, GameAction.EndPhase(Side.AXIS)), preset.id)
            val reason = assertIs<ReinforcementRejection.DeploymentNotFinished>(rejected.reason, preset.id)
            assertTrue(land(deu, 1) in reason.counters, preset.id)

            val closed =
                assertIs<ActionResult.Applied>(
                    engine.apply(engine.withDeploymentPlaced(start), GameAction.EndPhase(Side.AXIS)),
                )
            assertEquals(TurnPosition(0, Side.USSR, StandardRuleset.DEPLOYMENT), closed.state.position, preset.id)
        }
    }

    @Test
    fun aDeploymentCounterWithoutALegalHexIsLostWhenThePhaseCloses() {
        val engine = engine(classic)
        val start = engine.start(seed = 1939)
        // Albania full of British counters: the Italian counter that deploys there has nowhere to go.
        val albania = landHexes("ITA-ALB")
        val british = catalog.counters.filter { it.nation == gbr }.map { it.id }
        assertTrue(british.size >= albania.size)
        val blocked =
            albania
                .zip(
                    british,
                ).fold(start) { state, (hex, id) -> state.withCounter(id, CounterLocation.OnMap(hex)) }
        val stuck =
            blocked.counters.entries
                .single { it.value == CounterLocation.PendingDeployment(TerritoryId("ITA-ALB")) }
                .key
        val placed = engine.withDeploymentPlaced(blocked)
        assertEquals(CounterLocation.PendingDeployment(TerritoryId("ITA-ALB")), placed.locationOf(stuck))

        val closed = assertIs<ActionResult.Applied>(engine.apply(placed, GameAction.EndPhase(Side.AXIS)))
        assertEquals(CounterLocation.Eliminated, closed.state.locationOf(stuck))
        assertTrue(ReinforcementEvent.ReinforcementsLost(listOf(stuck)) in closed.events)
    }

    @Test
    fun theNeutralsArePlacedByTheEngineAndStayStill() {
        for (preset in Europe1939Rulesets.all) {
            val engine = engine(preset)
            var state = engine.withDeploymentPlaced(engine.start(seed = 1939))
            repeat(3) {
                state =
                    assertIs<ActionResult.Applied>(engine.apply(state, GameAction.EndPhase(state.activeSide))).state
            }
            assertEquals(1, state.turn, preset.id)

            val neutrals = catalog.counters.filter { it.nation in listOf("ESP", "SWE", "CHE", "TUR").map(::NationId) }
            assertTrue(neutrals.isNotEmpty())
            for (counter in neutrals) {
                val hex = assertIs<CounterLocation.OnMap>(state.locationOf(counter.id), "${counter.id}").hex
                val territory =
                    map.territoryAt(hex)?.nation
                        ?: map.neighborsInMap(hex).firstNotNullOf { map.territoryAt(it.coord)?.nation }
                assertEquals(counter.nation, territory, "${counter.id}")
                if (counter.type == CounterType.LAND) assertTrue(map.hex(hex)?.city != null, "${counter.id} on a city")
            }
            // Spain spreads its three land counters over its cities in id order.
            val spanish =
                neutrals.filter { it.nation == esp && it.type == CounterType.LAND }.map {
                    state.locationOf(
                        it.id,
                    )
                }
            assertEquals(spanish.size, spanish.distinct().size, preset.id)

            // Nobody plays a neutral: it does not move until it enters the war.
            val spaniard = neutrals.first { it.nation == esp }.id
            val from = (state.locationOf(spaniard) as CounterLocation.OnMap).hex
            val next = map.neighborsInMap(from).first { it.isLand }.coord
            val moved = engine.apply(state, GameAction.MoveCounter(state.activeSide, spaniard, listOf(next)))
            assertEquals(
                ActionResult.Rejected(EngineRejection.NotOwnCounter(spaniard, state.activeSide)),
                moved,
                preset.id,
            )
        }
    }

    @Test
    fun theRealDeploymentReplaysIdenticallyByteByByte() {
        for (preset in Europe1939Rulesets.all) {
            val engine = engine(preset)
            val start = engine.start(seed = 1939)
            val actions = mutableListOf<GameAction>()
            var state = start
            while (state.turn == 0) {
                val side = state.activeSide
                for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
                    val pending = location as? CounterLocation.PendingDeployment ?: continue
                    val counter = catalog.counters.first { it.id == id }
                    if (state.sideOf(counter.nation) != side) continue
                    val hexes = Placement.deploymentHexes(context(preset), state, pending.territory, counter.type, side)
                    val action = GameAction.PlaceCounter(side, id, hexes[id.value.hashCode().mod(hexes.size)])
                    state = assertIs<ActionResult.Applied>(engine.apply(state, action), "$action").state
                    actions += action
                }
                val end = GameAction.EndPhase(side)
                state = assertIs<ActionResult.Applied>(engine.apply(state, end), preset.id).state
                actions += end
            }
            assertTrue(state.counters.values.none { it is CounterLocation.PendingDeployment }, preset.id)

            val saved = GameJson.encodeSavedGame(SavedGame(start, actions))
            val replayed = assertIs<ReplayResult.Completed>(engine.replay(GameJson.decodeSavedGame(saved))).state
            assertEquals(GameJson.encodeState(state), GameJson.encodeState(replayed), preset.id)
        }
    }

    // Reinforcements.

    @Test
    fun reinforcementsArriveInTheirTurnAndGoToAFreeTerritoryOfTheSide() {
        for (preset in Europe1939Rulesets.all) {
            val state = reinforcing(preset, 2, Side.AXIS)
            val context = context(preset)
            assertEquals(listOf(land(deu, 13), land(deu, 14)), Reinforcements.available(context, state), preset.id)

            val berlin = cityHex("berlin")
            assertPlaced(place(preset, state, land(deu, 13), berlin), land(deu, 13), berlin, "own homeland")
            val rome = cityHex("rome")
            assertPlaced(place(preset, state, land(deu, 13), rome), land(deu, 13), rome, "an ally of the side")
            val farGerman = landHexes("DEU").last()
            assertPlaced(
                place(preset, state, land(deu, 13), farGerman),
                land(deu, 13),
                farGerman,
                "anywhere in a free territory",
            )
            assertIllegal(
                place(preset, state, land(deu, 13), cityHex("paris")),
                land(deu, 13),
                cityHex("paris"),
                "enemy",
            )
            assertIllegal(
                place(preset, state, land(deu, 13), cityHex("madrid")),
                land(deu, 13),
                cityHex("madrid"),
                "neutral",
            )
            assertIllegal(
                place(preset, state, land(deu, 13), cityHex("moscow")),
                land(deu, 13),
                cityHex("moscow"),
                "not at war",
            )

            assertEquals(
                ActionResult.Rejected(ReinforcementRejection.NotPlaceable(land(deu, 15))),
                place(preset, state, land(deu, 15), berlin),
                "a counter of a later turn",
            )
        }
    }

    @Test
    fun noReinforcementGoesOnAHexWithCountersOfAnotherSide() {
        val state = reinforcing(classic, 2, Side.AXIS)
        val berlin = cityHex("berlin")
        val occupied = state.withCounter(land(gbr, 8), CounterLocation.OnMap(berlin))
        assertIllegal(place(classic, occupied, land(deu, 13), berlin), land(deu, 13), berlin, "enemy on the hex")
        val withAlly = state.withCounter(land(NationId("ITA"), 11), CounterLocation.OnMap(berlin))
        assertPlaced(
            place(classic, withAlly, land(deu, 13), berlin),
            land(deu, 13),
            berlin,
            "a counter of the same side",
        )
    }

    @Test
    fun inAnInvadedTerritoryOnlyTheCitiesNotTakenAndTheirNeighboursCount() {
        for (preset in Europe1939Rulesets.all) {
            // The axis holds every French city but Bordeaux: France is invaded.
            val bordeaux = CityId("bordeaux")
            val taken = citiesOf("FRA").filter { it != bordeaux }
            val invade = { state: GameState -> taken.fold(state) { s, city -> s.withCityOwner(city, deu) } }
            val base = invade(reinforcing(preset, 2, Side.WESTERN_ALLIES))
            val french = land(fra, 6)
            assertEquals(
                listOf(french),
                Reinforcements.available(context(preset), base).filter { it.value.startsWith("FRA") },
            )

            val heldHex = cityHex("bordeaux")
            assertPlaced(place(preset, base, french, heldHex), french, heldHex, "a city not taken")
            val france = landHexes("FRA").toSet()
            val nextTo = heldHex.neighbors().first { it in france && map.hex(it)?.city == null }
            assertPlaced(place(preset, base, french, nextTo), french, nextTo, "next to a city not taken")
            val far = landHexes("FRA").first { it != heldHex && !it.isAdjacentTo(heldHex) && map.hex(it)?.city == null }
            assertIllegal(place(preset, base, french, far), french, far, "far from the cities not taken")
            assertIllegal(place(preset, base, french, cityHex("paris")), french, cityHex("paris"), "a city taken")
            val navalAnchor = heldHex.neighbors().first { map.hex(it)?.terrain == Terrain.SEA }
            // The sea off Marseille, a city taken: no fleet goes there while France is invaded.
            val elsewhere = cityHex("marseille").neighbors().first { map.hex(it)?.terrain == Terrain.SEA }
            assertTrue(
                navalAnchor in
                    Placement.reinforcementHexes(context(preset), base, CounterType.NAVAL, Side.WESTERN_ALLIES, fra),
            )
            assertFalse(
                elsewhere in
                    Placement.reinforcementHexes(
                        context(preset),
                        base,
                        CounterType.NAVAL,
                        Side.WESTERN_ALLIES,
                        fra,
                    ),
            )
            assertTrue(
                heldHex in
                    Placement.reinforcementHexes(context(preset), base, CounterType.AIR, Side.WESTERN_ALLIES, fra),
            )
            assertFalse(
                nextTo in
                    Placement.reinforcementHexes(
                        context(preset),
                        base,
                        CounterType.AIR,
                        Side.WESTERN_ALLIES,
                        fra,
                    ),
            )
            // A British reinforcement in invaded France follows the same limits.
            val british = invade(reinforcing(preset, 4, Side.WESTERN_ALLIES))
            assertIllegal(place(preset, british, land(gbr, 4), far), land(gbr, 4), far, "british, far")
            assertPlaced(
                place(preset, british, land(gbr, 4), heldHex),
                land(gbr, 4),
                heldHex,
                "british, in a city not taken",
            )
        }
    }

    @Test
    fun aNationWithEveryTerritoryConqueredReceivesNothingUntilItIsLiberated() {
        val french = listOf("FRA", "FRA-DZA", "FRA-TUN", "FRA-MAR", "FRA-SYR").flatMap(::citiesOf)
        val conquered =
            french.fold(
                reinforcing(classic, 2, Side.WESTERN_ALLIES),
            ) { state, city -> state.withCityOwner(city, deu) }
        val context = context(classic)
        assertTrue(Reinforcements.available(context, conquered).none { it.value.startsWith("FRA") })
        assertEquals(
            ActionResult.Rejected(ReinforcementRejection.NotPlaceable(land(fra, 6))),
            place(classic, conquered, land(fra, 6), cityHex("london")),
        )

        val liberated = conquered.withCityOwner(citiesOf("FRA-DZA").first(), fra)
        assertEquals(
            listOf(land(fra, 6)),
            Reinforcements.available(context, liberated).filter { it.value.startsWith("FRA") },
        )
        val london = cityHex("london")
        assertPlaced(
            place(classic, liberated, land(fra, 6), london),
            land(fra, 6),
            london,
            "a liberated nation receives again, in an allied territory",
        )
    }

    @Test
    fun theReinforcementsOfAConqueredNationAreLostAndTheNextOnesArriveOnceItIsLiberated() {
        // Italy receives land counters in turns 3 and 4.
        val ita = NationId("ITA")
        val context = context(classic)
        val italian = map.territoriesOf(ita).flatMap { citiesOf(it.id.value) }
        val conquered =
            italian.fold(reinforcing(classic, 3, Side.AXIS)) { state, city -> state.withCityOwner(city, gbr) }

        fun arrivingIn(
            state: GameState,
            turn: Int,
        ) = state.countersIn(CounterLocation.Reserve).filter {
            context.counter(it)?.nation == ita && context.reinforcementSchedule.arrivalOf(it) == Arrival.OnTurn(turn)
        }
        val dueNow = arrivingIn(conquered, 3)
        val next = arrivingIn(conquered, 4)
        assertTrue(dueNow.isNotEmpty() && next.isNotEmpty())

        // Closing the phase while conquered: the ones of this turn are lost, not kept in the reserve for ever.
        val closed = Reinforcements.closeReinforcements(context, conquered)
        dueNow.forEach { assertEquals(CounterLocation.Eliminated, closed.state.locationOf(it), "$it") }
        val lost =
            closed.events
                .filterIsInstance<ReinforcementEvent.ReinforcementsLost>()
                .single()
                .counters
        assertTrue(lost.containsAll(dueNow))

        // Liberated before turn 4: the ones of turn 4 arrive as usual.
        val liberated =
            closed.state
                .withCityOwner(italian.first(), ita)
                .copy(position = TurnPosition(4, Side.AXIS, StandardRuleset.REINFORCEMENTS))
        assertTrue(Reinforcements.available(context, liberated).containsAll(next))
    }

    @Test
    fun aReinforcementPlacedThisTurnMovesInTheSameTurn() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val engine = engine(preset)
            val state = reinforcing(preset, 2, Side.AXIS)
            val german =
                Reinforcements.available(context, state).first {
                    context.counter(it)?.let { counter -> counter.nation == deu && counter.type == CounterType.LAND } ==
                        true
                }
            val berlin = cityHex("berlin")
            val placed = assertIs<ActionResult.Applied>(place(preset, state, german, berlin), preset.id).state
            val movement = assertIs<ActionResult.Applied>(engine.apply(placed, GameAction.EndPhase(Side.AXIS))).state
            assertEquals(StandardRuleset.MOVEMENT, movement.phase, preset.id)
            val reach = assertNotNull(Movement.reachable(context, movement, german), preset.id)
            val next = reach.destinations.keys.first { it != berlin }
            val path = assertNotNull(reach.pathTo(next), preset.id)

            val moved = engine.apply(movement, GameAction.MoveCounter(Side.AXIS, german, path))

            assertEquals(
                CounterLocation.OnMap(next),
                assertIs<ActionResult.Applied>(moved, preset.id).state.locationOf(german),
            )
        }
    }

    @Test
    fun anEnemyTerritoryConqueredWholeByTheSideCountsAsItsOwn() {
        val poland = citiesOf("POL")
        val state = poland.fold(reinforcing(classic, 2, Side.AXIS)) { s, city -> s.withCityOwner(city, deu) }
        val warsaw = cityHex("warsaw")
        assertPlaced(place(classic, state, land(deu, 13), warsaw), land(deu, 13), warsaw, "conquered by the axis")
        val polish = landHexes("POL").last()
        assertPlaced(place(classic, state, land(deu, 13), polish), land(deu, 13), polish, "anywhere in it")

        val half = state.withCityOwner(poland.first(), NationId("POL"))
        val polishHex = cityHex(poland.last().value)
        assertIllegal(place(classic, half, land(deu, 13), polishHex), land(deu, 13), polishHex, "not conquered whole")
    }

    @Test
    fun theUnitedStatesReinforceInTheTerritoriesOfTheWesternAllies() {
        for (preset in Europe1939Rulesets.all) {
            // The United States enter the war when turn 8 starts, before these reinforcements.
            val reached = reinforcing(preset, 8, Side.WESTERN_ALLIES)
            val state = reached.withNation(usa, reached.nations.getValue(usa).copy(atWar = true))
            val american = land(usa, 1)
            assertTrue(american in Reinforcements.available(context(preset), state), preset.id)
            assertPlaced(place(preset, state, american, cityHex("london")), american, cityHex("london"), "in Britain")
            assertPlaced(place(preset, state, american, cityHex("cairo")), american, cityHex("cairo"), "in Egypt")
            assertIllegal(place(preset, state, american, cityHex("moscow")), american, cityHex("moscow"), "in the USSR")
            val naval = counter(usa, CounterType.NAVAL, 1)
            assertPlaced(
                place(preset, state, naval, coastOf("GBR")),
                naval,
                coastOf("GBR"),
                "a fleet on a British coast",
            )
            val air = counter(usa, CounterType.AIR, 1)
            val notAirport = landHexes("GBR").first { map.hex(it)?.hasAirport == false }
            assertIllegal(place(preset, state, air, notAirport), air, notAirport, "a plane off an airport")
        }
    }

    @Test
    fun theUssrReceivesItsReinforcementsBeforeEnteringTheWar() {
        for (preset in Europe1939Rulesets.all) {
            val state = reinforcing(preset, 2, Side.USSR)
            assertFalse(state.isAtWar(sun))
            val soviet = land(sun, 11)
            assertEquals(listOf(soviet), Reinforcements.available(context(preset), state), preset.id)
            assertPlaced(place(preset, state, soviet, cityHex("moscow")), soviet, cityHex("moscow"), preset.id)
        }
    }

    @Test
    fun aNationOutOfTheWarReinforcesOnlyInItsOwnTerritory() {
        val home = (map.hexesOf(TerritoryId("SUN")) + map.hexesOf(TerritoryId("SUN-BAL"))).toSet()
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val state = reinforcing(preset, 2, Side.USSR)
            assertFalse(state.isAtWar(sun))
            val soviet = land(sun, 11)

            assertIllegal(place(preset, state, soviet, cityHex("warsaw")), soviet, cityHex("warsaw"), preset.id)
            assertPlaced(place(preset, state, soviet, cityHex("moscow")), soviet, cityHex("moscow"), preset.id)
            val options =
                Reinforcements.options(
                    context,
                    state,
                    StandardRuleset.DEPLOYMENT,
                    StandardRuleset.REINFORCEMENTS,
                )
            assertTrue(options.getValue(soviet).isNotEmpty(), preset.id)
            assertTrue(options.getValue(soviet).all { it in home }, "${preset.id}: ${options.getValue(soviet) - home}")

            val atWar = state.withNation(sun, state.nations.getValue(sun).copy(atWar = true))
            assertPlaced(
                place(preset, atWar, soviet, cityHex("warsaw")),
                soviet,
                cityHex("warsaw"),
                "${preset.id} at war",
            )
        }
    }

    @Test
    fun reinforcementsNotPlacedAreLostWhenThePhaseCloses() {
        for (preset in Europe1939Rulesets.all) {
            val engine = engine(preset)
            val state = reinforcing(preset, 2, Side.AXIS)
            val placed = assertIs<ActionResult.Applied>(place(preset, state, land(deu, 13), cityHex("berlin"))).state

            val closed = assertIs<ActionResult.Applied>(engine.apply(placed, GameAction.EndPhase(Side.AXIS)))
            assertEquals(CounterLocation.Eliminated, closed.state.locationOf(land(deu, 14)), preset.id)
            assertEquals(CounterLocation.OnMap(cityHex("berlin")), closed.state.locationOf(land(deu, 13)), preset.id)
            assertEquals(ReinforcementEvent.ReinforcementsLost(listOf(land(deu, 14))), closed.events.first(), preset.id)
            assertEquals(TurnPosition(2, Side.AXIS, StandardRuleset.MOVEMENT), closed.state.position, preset.id)
            // Counters of later turns stay in the reserve.
            assertEquals(CounterLocation.Reserve, closed.state.locationOf(land(deu, 15)), preset.id)
        }
    }

    @Test
    fun turnsPastTheLastOneHaveNoReinforcements() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val state =
                reinforcing(
                    preset,
                    18,
                    Side.AXIS,
                ).copy(position = TurnPosition(19, Side.AXIS, StandardRuleset.REINFORCEMENTS))
            assertEquals(emptyList(), Reinforcements.available(context, state), preset.id)
            val closed = Reinforcements.closeReinforcements(context, state)
            assertEquals(state, closed.state, preset.id)
            assertEquals(emptyList(), closed.events, preset.id)
        }
    }

    // Specials of the advanced preset.

    @Test
    fun aKeyCityBonusArrivesOnceWhenTheSideHoldsTheCity() {
        val held = reinforcing(advanced, 3, Side.AXIS).withCityOwner(CityId("suez"), deu)
        val bonus = land(deu, 29)
        assertTrue(bonus in Reinforcements.available(context(advanced), held))
        assertPlaced(place(advanced, held, bonus, cityHex("berlin")), bonus, cityHex("berlin"), "the bonus")

        val withoutCity = reinforcing(advanced, 3, Side.AXIS)
        assertFalse(bonus in Reinforcements.available(context(advanced), withoutCity))
        val inClassic = reinforcing(classic, 3, Side.AXIS).withCityOwner(CityId("suez"), deu)
        assertTrue(
            Reinforcements.available(context(classic), inClassic).none {
                it == land(deu, 29) ||
                    it == land(deu, 30)
            },
        )

        // Not placed: lost, and it does not come back the next time.
        val closed = assertIs<ActionResult.Applied>(engine(advanced).apply(held, GameAction.EndPhase(Side.AXIS))).state
        assertEquals(CounterLocation.Eliminated, closed.locationOf(bonus))
        val later =
            closed.copy(
                position = TurnPosition(5, Side.AXIS, StandardRuleset.REINFORCEMENTS),
                turnOrder =
                    advanced.config.turnOrder
                        .ruleFor(5)
                        .sides,
            )
        assertFalse(bonus in Reinforcements.available(context(advanced), later))
        // The other bonus of the axis (the second city) is still to come.
        val stalingrad = later.withCityOwner(CityId("stalingrad"), deu)
        assertTrue(land(deu, 30) in Reinforcements.available(context(advanced), stalingrad))
    }

    @Test
    fun theDeferredMinorsStartInTheReserveAndArriveInTheirTurn() {
        val advancedStart = engine(advanced).start(seed = 1939)
        val classicStart = engine(classic).start(seed = 1939)
        val romanian = land(rou, 1)
        assertEquals(CounterLocation.Reserve, advancedStart.locationOf(romanian))
        assertEquals(CounterLocation.PendingDeployment(TerritoryId("ROU")), classicStart.locationOf(romanian))
        assertTrue(advancedStart.isAtWar(rou))

        val turn5 = reinforcing(advanced, 5, Side.AXIS)
        assertTrue(Reinforcements.available(context(advanced), turn5).none { it.value.startsWith("ROU") })
        assertTrue(land(NationId("BGR"), 1) in Reinforcements.available(context(advanced), turn5))
        val turn6 = reinforcing(advanced, 6, Side.AXIS)
        val bucharest = cityHex("bucharest")
        assertTrue(romanian in Reinforcements.available(context(advanced), turn6))
        assertPlaced(place(advanced, turn6, romanian, bucharest), romanian, bucharest, "in its own country")
    }

    @Test
    fun aNeutralJoinsTheSideThatHoldsTheCityOfItsSpecial() {
        val gibraltar = CityId("gibraltar")
        val held = reinforcing(advanced, 4, Side.AXIS).withCityOwner(gibraltar, deu)
        val joined = assertIs<ActionResult.Applied>(engine(advanced).apply(held, GameAction.EndPhase(Side.AXIS)))
        assertEquals(Side.AXIS, joined.state.sideOf(esp))
        assertTrue(joined.state.isAtWar(esp))
        assertTrue(
            ReinforcementEvent.NationJoinedSide(
                esp,
                Side.AXIS,
                setup.specials.first { it.id.value == "spain-joins-axis" }.id,
            ) in
                joined.events,
        )

        val inClassic = reinforcing(classic, 4, Side.AXIS).withCityOwner(gibraltar, deu)
        val stays = assertIs<ActionResult.Applied>(engine(classic).apply(inClassic, GameAction.EndPhase(Side.AXIS)))
        assertEquals(Side.NEUTRAL, stays.state.sideOf(esp))

        // Only in the phase of the side of the condition, and only while the nation is neutral.
        val otherSide = reinforcing(advanced, 4, Side.WESTERN_ALLIES).withCityOwner(gibraltar, deu)
        val notYet =
            assertIs<ActionResult.Applied>(engine(advanced).apply(otherSide, GameAction.EndPhase(Side.WESTERN_ALLIES)))
        assertEquals(Side.NEUTRAL, notYet.state.sideOf(esp))
        val atWar = held.withNation(esp, held.nations.getValue(esp).copy(side = Side.WESTERN_ALLIES, atWar = true))
        val kept = assertIs<ActionResult.Applied>(engine(advanced).apply(atWar, GameAction.EndPhase(Side.AXIS)))
        assertEquals(Side.WESTERN_ALLIES, kept.state.sideOf(esp))
    }

    @Test
    fun theScheduleFollowsTheSetup() {
        val classicSchedule = ReinforcementSchedule.of(catalog, setup, classic.config.specials)
        val advancedSchedule = ReinforcementSchedule.of(catalog, setup, advanced.config.specials)
        assertEquals(null, classicSchedule.arrivalOf(land(deu, 1)))
        assertEquals(Arrival.OnTurn(2), classicSchedule.arrivalOf(land(deu, 13)))
        assertEquals(Arrival.OnTurn(11), classicSchedule.arrivalOf(land(deu, 28)))
        assertEquals(null, classicSchedule.arrivalOf(land(deu, 29)))
        assertIs<Arrival.OnCondition>(advancedSchedule.arrivalOf(land(deu, 29)))
        assertEquals(Arrival.OnTurn(6), advancedSchedule.arrivalOf(land(rou, 1)))
        assertEquals(Arrival.OnTurn(8), classicSchedule.arrivalOf(land(usa, 1)))
        // Volunteers are not applied: the Spanish counters deploy at the start.
        assertEquals(null, advancedSchedule.arrivalOf(land(esp, 3)))
    }
}

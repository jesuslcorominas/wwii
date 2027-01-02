package com.jesuslcorominas.mesademando.core.transport

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementEvent
import com.jesuslcorominas.mesademando.core.movement.MovementRejection
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.EmbarkCost
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.AA
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.BB
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.NN
import com.jesuslcorominas.mesademando.core.transport.TransportWorld.counter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TransportTest {
    private val aaLand1 = counter(AA, 'L', 1)
    private val aaLand2 = counter(AA, 'L', 2)
    private val aaLand3 = counter(AA, 'L', 3)
    private val aaShip1 = counter(AA, 'N', 1)
    private val aaShip2 = counter(AA, 'N', 2)
    private val aaPlane1 = counter(AA, 'A', 1)
    private val bbLand1 = counter(BB, 'L', 1)
    private val bbPlane1 = counter(BB, 'A', 1)

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun game(
        placed: Map<CounterId, HexCoord>,
        rules: RulesConfig = TransportWorld.classic,
        side: Side = Side.AXIS,
        aboard: Map<CounterId, CounterId> = emptyMap(),
    ): TransportGame {
        val context = TransportWorld.context(rules)
        var state = TransportWorld.state(context, placed, side)
        aboard.forEach { (cargo, carrier) -> state = state.withCounter(cargo, CounterLocation.Aboard(carrier)) }
        return TransportGame(context, state)
    }

    private fun embark(
        counter: CounterId,
        carrier: CounterId,
        vararg path: HexCoord,
        side: Side = Side.AXIS,
    ) = GameAction.Embark(side, counter, carrier, path.toList())

    private fun disembark(
        counter: CounterId,
        hex: HexCoord,
        side: Side = Side.AXIS,
    ) = GameAction.Disembark(side, counter, hex)

    private fun move(
        counter: CounterId,
        vararg path: HexCoord,
        side: Side = Side.AXIS,
    ) = GameAction.MoveCounter(side, counter, path.toList())

    // --- Naval transport with points (classic) ---

    @Test
    fun aLandCounterWalksToTheCoastBoardsAndLandsInTheSameTurnWhenThePointsAreEnough() {
        val game = game(mapOf(aaLand1 to hex(2, 1), aaShip1 to hex(5, 1)))

        val boarded = game.play(embark(aaLand1, aaShip1, hex(3, 1), hex(4, 1)))

        assertEquals(CounterLocation.Aboard(aaShip1), game.state.locationOf(aaLand1))
        assertEquals(3, game.state.transport.spentBy(aaLand1))
        assertTrue(game.state.movement.hasMoved(aaLand1))
        assertEquals(
            listOf(TransportEvent.Embarked(aaLand1, aaShip1, hex(2, 1), listOf(hex(3, 1), hex(4, 1)), 3)),
            boarded.events.filterIsInstance<TransportEvent>(),
        )

        val landed = game.play(disembark(aaLand1, hex(6, 1)))

        assertEquals(CounterLocation.OnMap(hex(6, 1)), game.state.locationOf(aaLand1))
        assertTrue(TransportEvent.Disembarked(aaLand1, aaShip1, hex(6, 1)) in landed.events)
        assertTrue(game.state.movement.hasMoved(aaShip1), "the carrier cannot go on after dropping cargo")
        assertEquals(MovementRejection.AlreadyMoved(aaShip1), game.rejection(move(aaShip1, hex(5, 2))))
        assertEquals(MovementRejection.AlreadyMoved(aaLand1), game.rejection(move(aaLand1, hex(7, 1))))
    }

    @Test
    fun aCounterWithoutPointsLeftLandsOnAnotherTurn() {
        val game = game(mapOf(aaLand1 to hex(0, 1), aaShip1 to hex(5, 1)))
        game.play(embark(aaLand1, aaShip1, hex(1, 1), hex(2, 1), hex(3, 1), hex(4, 1)))

        assertEquals(TransportRejection.NotEnoughMovement(6, 5), game.rejection(disembark(aaLand1, hex(6, 1))))

        game.state = TransportWorld.nextTurn(game.state)
        game.play(disembark(aaLand1, hex(6, 1)))
        assertEquals(CounterLocation.OnMap(hex(6, 1)), game.state.locationOf(aaLand1))
    }

    @Test
    fun boardingCannotCostMoreThanTheMovementFactor() {
        val game = game(mapOf(aaLand1 to hex(0, 0), aaShip1 to hex(5, 1)))

        val path = arrayOf(hex(1, 0), hex(2, 0), hex(3, 0), hex(4, 0), hex(4, 1))
        assertEquals(TransportRejection.NotEnoughMovement(6, 5), game.rejection(embark(aaLand1, aaShip1, *path)))
    }

    @Test
    fun aClassicShipCarriesOneCounter() {
        val game = game(mapOf(aaLand1 to hex(4, 1), aaLand2 to hex(4, 2), aaShip1 to hex(5, 1)))
        game.play(embark(aaLand1, aaShip1))

        assertEquals(TransportRejection.CarrierFull(aaShip1, 1), game.rejection(embark(aaLand2, aaShip1)))
    }

    @Test
    fun theLoadedShipSailsAndTheCargoLandsWhereItStops() {
        val game = game(mapOf(aaShip1 to hex(5, 1)), aboard = mapOf(aaLand1 to aaShip1))

        game.play(move(aaShip1, hex(5, 2), hex(5, 3), hex(6, 3), hex(7, 3)))
        assertEquals(CounterLocation.Aboard(aaShip1), game.state.locationOf(aaLand1), "cargo travels with its carrier")
        // (6,4) is in Neutria: landing there would be an aggression, but it is allowed.
        assertEquals(
            listOf(hex(7, 2), hex(8, 2), hex(6, 4)),
            Transport.landingOptions(game.context, game.state, aaLand1),
        )

        game.play(disembark(aaLand1, hex(7, 2)))
        assertEquals(CounterLocation.OnMap(hex(7, 2)), game.state.locationOf(aaLand1))
    }

    @Test
    fun cargoNeitherMovesNorBoardsAgain() {
        val game = game(mapOf(aaShip1 to hex(5, 1), aaShip2 to hex(5, 2)), aboard = mapOf(aaLand1 to aaShip1))

        assertEquals(MovementRejection.NotOnMap(aaLand1), game.rejection(move(aaLand1, hex(4, 1))))
        assertEquals(TransportRejection.NotOnMap(aaLand1), game.rejection(embark(aaLand1, aaShip2)))
    }

    // --- Naval transport with the whole movement (advanced) ---

    @Test
    fun anAdvancedShipCarriesTwoCountersThatTravelAsTheirWholeMove() {
        val game =
            game(
                mapOf(aaLand1 to hex(4, 1), aaLand2 to hex(4, 2), aaShip1 to hex(5, 1)),
                rules = TransportWorld.advanced,
            )

        game.play(embark(aaLand1, aaShip1))
        game.play(embark(aaLand2, aaShip1))
        assertEquals(5, game.state.transport.spentBy(aaLand1))
        assertEquals(listOf(aaLand1, aaLand2), game.state.countersAboard(aaShip1))

        game.play(move(aaShip1, hex(5, 2), hex(5, 3), hex(6, 3)))
        game.play(disembark(aaLand1, hex(6, 2)))
        game.play(disembark(aaLand2, hex(7, 2)))

        assertEquals(CounterLocation.OnMap(hex(6, 2)), game.state.locationOf(aaLand1))
        assertEquals(CounterLocation.OnMap(hex(7, 2)), game.state.locationOf(aaLand2))
        assertEquals(MovementRejection.AlreadyMoved(aaLand1), game.rejection(move(aaLand1, hex(7, 1))))
    }

    @Test
    fun withTheWholeMovementTheCounterMustStartNextToTheCarrier() {
        val game = game(mapOf(aaLand1 to hex(3, 1), aaShip1 to hex(5, 1)), rules = TransportWorld.advanced)

        assertEquals(TransportRejection.MustStartNextToCarrier, game.rejection(embark(aaLand1, aaShip1, hex(4, 1))))
        assertEquals(emptyMap(), Transport.boardingOptions(game.context, game.state, aaLand1))
    }

    @Test
    fun anAdvancedShipIsFullWithTwoCounters() {
        val game =
            game(
                mapOf(aaLand3 to hex(4, 1), aaShip1 to hex(5, 1)),
                rules = TransportWorld.advanced,
                aboard = mapOf(aaLand1 to aaShip1, aaLand2 to aaShip1),
            )

        assertEquals(TransportRejection.CarrierFull(aaShip1, 2), game.rejection(embark(aaLand3, aaShip1)))
    }

    @Test
    fun cargoAboardSinceAnotherTurnLandsWithTheWholeMovement() {
        val game =
            game(mapOf(aaShip1 to hex(5, 1)), rules = TransportWorld.advanced, aboard = mapOf(aaLand1 to aaShip1))

        game.play(disembark(aaLand1, hex(6, 1)))

        assertTrue(game.state.movement.hasMoved(aaLand1))
    }

    // --- Who carries what, where and when ---

    @Test
    fun onlyLandCountersAreCarriedAndOnlyShipsAndPlanesCarry() {
        val game = game(mapOf(aaLand1 to hex(4, 1), aaLand2 to hex(4, 2), aaShip1 to hex(5, 1), aaShip2 to hex(5, 2)))

        assertEquals(TransportRejection.NotCargo(aaShip2), game.rejection(embark(aaShip2, aaShip1)))
        assertEquals(TransportRejection.NotCarrier(aaLand2), game.rejection(embark(aaLand1, aaLand2)))
    }

    @Test
    fun theCounterHasToEndNextToTheCarrier() {
        val game = game(mapOf(aaLand1 to hex(2, 1), aaShip1 to hex(5, 1)))

        assertEquals(TransportRejection.NotNextToCarrier(aaShip1, hex(2, 1)), game.rejection(embark(aaLand1, aaShip1)))
        assertEquals(
            TransportRejection.NotNextToCarrier(aaShip1, hex(3, 1)),
            game.rejection(embark(aaLand1, aaShip1, hex(3, 1))),
        )
    }

    @Test
    fun transportOnlyHappensInTheMovementPhase() {
        val game = game(mapOf(aaLand1 to hex(4, 1), aaShip1 to hex(5, 1)))
        game.state = game.state.copy(position = game.state.position.copy(phase = StandardRuleset.COMBAT))

        assertEquals(TransportRejection.NotMovementPhase("combat"), game.rejection(embark(aaLand1, aaShip1)))
        val aboard = game.state.withCounter(aaLand1, CounterLocation.Aboard(aaShip1))
        assertEquals(
            TransportRejection.NotMovementPhase("combat"),
            Transport.disembark(game.context, aboard, disembark(aaLand1, hex(4, 1)), PhaseId("movement")).let {
                (it as ActionResult.Rejected).reason
            },
        )
    }

    @Test
    fun aPathIntoAnEnemyZoneOfControlStopsTheCounterBeforeItBoards() {
        // (4,1) is next to the Bravo counter in (4,0).
        val blocked = game(mapOf(aaLand1 to hex(3, 2), aaShip1 to hex(5, 1), bbLand1 to hex(4, 0)))
        val game = game(mapOf(aaLand2 to hex(4, 1), aaShip1 to hex(5, 1), bbLand1 to hex(4, 0)))

        assertEquals(
            TransportRejection.StoppedByZoneOfControl(hex(4, 1)),
            blocked.rejection(embark(aaLand1, aaShip1, hex(4, 1))),
        )
        // Starting in the zone does not stop a counter from boarding.
        game.play(embark(aaLand2, aaShip1))
    }

    @Test
    fun landingNextToAnEnemyForcesACombat() {
        val game = game(mapOf(aaShip1 to hex(5, 1), bbLand1 to hex(7, 1)), aboard = mapOf(aaLand1 to aaShip1))

        val landed = game.play(disembark(aaLand1, hex(6, 1)))

        assertEquals(listOf(hex(7, 1)), game.state.movement.mustAttack[aaLand1])
        assertTrue(MovementEvent.ZoneOfControlEntered(aaLand1, hex(6, 1), listOf(hex(7, 1))) in landed.events)
    }

    @Test
    fun landingInANeutralIsAnAggression() {
        for (rules in listOf(TransportWorld.classic, TransportWorld.advanced)) {
            val game = game(mapOf(aaShip1 to hex(6, 3)), rules = rules, aboard = mapOf(aaLand1 to aaShip1))

            game.play(disembark(aaLand1, hex(6, 4)))

            assertTrue(game.state.isAtWar(NN))
            assertEquals(Side.WESTERN_ALLIES, game.state.sideOf(NN))
        }
    }

    @Test
    fun theTransportFunctionsRejectHexesOffTheBoard() {
        val game =
            game(
                mapOf(aaLand1 to hex(4, 1), aaShip1 to hex(5, 1), aaPlane1 to hex(0, 0)),
                aboard = mapOf(aaLand2 to aaShip1, aaLand3 to aaPlane1),
            )
        val off = hex(40, 40)
        val movement = StandardRuleset.MOVEMENT
        val context = game.context
        val state = game.state

        assertEquals(
            ActionResult.Rejected(EngineRejection.HexNotOnMap(off)),
            Transport.embark(context, state, embark(aaLand1, aaShip1, off), movement),
        )
        assertEquals(
            ActionResult.Rejected(EngineRejection.HexNotOnMap(off)),
            Transport.disembark(context, state, disembark(aaLand2, off), movement),
        )
        assertEquals(
            ActionResult.Rejected(EngineRejection.HexNotOnMap(off)),
            Transport.resolveMove(context, state, move(aaPlane1, off), movement),
        )
    }

    @Test
    fun cargoCannotLandInANationThatCannotBeEnteredNorOnAnOccupiedHex() {
        val game =
            game(
                mapOf(aaShip1 to TransportWorld.STRAIT, aaLand2 to TransportWorld.NORTH_SHORE),
                rules = TransportWorld.closedUssr(TransportWorld.classic),
                aboard = mapOf(aaLand1 to aaShip1),
            )

        assertEquals(TransportRejection.CannotLand(hex(3, 4)), game.rejection(disembark(aaLand1, hex(3, 4))))
        assertEquals(TransportRejection.CannotLand(hex(4, 2)), game.rejection(disembark(aaLand1, hex(4, 2))))
        assertEquals(
            TransportRejection.NotNextToCarrier(aaShip1, hex(2, 2)),
            game.rejection(disembark(aaLand1, hex(2, 2))),
        )
        assertEquals(emptyList(), Transport.landingOptions(game.context, game.state, aaLand1))
        assertEquals(TransportRejection.NotAboard(aaLand2), game.rejection(disembark(aaLand2, hex(3, 2))))
    }

    // --- Air transport ---

    @Test
    fun aPlaneCarriesACounterFromAControlledAirportToAnother() {
        val game = game(mapOf(aaLand1 to hex(1, 0), aaPlane1 to hex(0, 0)))

        game.play(embark(aaLand1, aaPlane1))
        game.play(move(aaPlane1, hex(1, 0), hex(2, 0)))
        game.play(disembark(aaLand1, hex(3, 0)))

        assertEquals(CounterLocation.OnMap(hex(3, 0)), game.state.locationOf(aaLand1))
        assertEquals(CounterLocation.OnMap(hex(2, 0)), game.state.locationOf(aaPlane1))
    }

    @Test
    fun aLoadedPlaneHasToEndAtAnAirportItsSideControls() {
        val game = game(mapOf(aaPlane1 to hex(0, 0)), aboard = mapOf(aaLand1 to aaPlane1))

        assertEquals(
            TransportRejection.NotAtControlledAirport(aaPlane1, hex(1, 0)),
            game.rejection(move(aaPlane1, hex(1, 0))),
        )
        val toBravo = arrayOf(hex(1, 0), hex(2, 0), hex(3, 0), hex(4, 0), hex(5, 0), hex(6, 0), hex(7, 0))
        assertEquals(
            TransportRejection.NotAtControlledAirport(aaPlane1, hex(7, 0)),
            game.rejection(move(aaPlane1, *toBravo)),
        )
    }

    @Test
    fun anAlliedSideAirportIsNotControlled() {
        val game = game(mapOf(bbLand1 to hex(8, 1), bbPlane1 to hex(8, 2)), side = Side.WESTERN_ALLIES)
        game.play(embark(bbLand1, bbPlane1, side = Side.WESTERN_ALLIES))

        val toRed =
            arrayOf(hex(7, 3), hex(6, 3), hex(5, 3), hex(4, 3), hex(3, 3), hex(2, 3), hex(1, 3), hex(0, 4), hex(0, 5))
        assertEquals(
            TransportRejection.NotAtControlledAirport(bbPlane1, hex(0, 5)),
            game.rejection(move(bbPlane1, *toRed, side = Side.WESTERN_ALLIES)),
        )
    }

    @Test
    fun aPlaneOutsideAControlledAirportCarriesNothing() {
        val game = game(mapOf(aaLand1 to hex(1, 0), aaPlane1 to hex(1, 1)))

        assertEquals(
            TransportRejection.NotAtControlledAirport(aaPlane1, hex(1, 1)),
            game.rejection(embark(aaLand1, aaPlane1)),
        )
    }

    @Test
    fun anAdvancedPlaneCarriesOneCounterFromAirportToAirportAsItsWholeMove() {
        val game =
            game(mapOf(aaLand1 to hex(1, 0), aaLand2 to hex(0, 1), aaPlane1 to hex(0, 0)), TransportWorld.advanced)

        game.play(embark(aaLand1, aaPlane1))
        assertEquals(5, game.state.transport.spentBy(aaLand1))
        assertEquals(TransportRejection.CarrierFull(aaPlane1, 1), game.rejection(embark(aaLand2, aaPlane1)))
        assertEquals(
            TransportRejection.NotAtControlledAirport(aaPlane1, hex(1, 0)),
            game.rejection(move(aaPlane1, hex(1, 0))),
        )

        game.play(move(aaPlane1, hex(1, 0), hex(2, 0)))
        game.play(disembark(aaLand1, hex(3, 0)))

        assertEquals(CounterLocation.OnMap(hex(3, 0)), game.state.locationOf(aaLand1))
        assertEquals(MovementRejection.AlreadyMoved(aaLand1), game.rejection(move(aaLand1, hex(4, 0))))
    }

    @Test
    fun anAdvancedCounterCannotWalkToThePlaneNorBoardOneOutsideAnAirport() {
        val walking = game(mapOf(aaLand1 to hex(2, 1), aaPlane1 to hex(0, 0)), TransportWorld.advanced)
        val outside = game(mapOf(aaLand1 to hex(1, 0), aaPlane1 to hex(1, 1)), TransportWorld.advanced)

        assertEquals(
            TransportRejection.MustStartNextToCarrier,
            walking.rejection(embark(aaLand1, aaPlane1, hex(2, 0), hex(1, 0))),
        )
        assertEquals(
            TransportRejection.NotAtControlledAirport(aaPlane1, hex(1, 1)),
            outside.rejection(embark(aaLand1, aaPlane1)),
        )
        assertEquals(emptyMap(), Transport.boardingOptions(outside.context, outside.state, aaLand1))
    }

    @Test
    fun noBoardingOptionCostsMoreThanTheFactorEvenNextToTheCarrier() {
        val expensive =
            TransportWorld.classic.copy(
                transport = TransportWorld.classic.transport.copy(embarkCost = EmbarkCost.Points(6, 1)),
            )
        val game = game(mapOf(aaLand1 to hex(4, 1), aaShip1 to hex(5, 1)), expensive)

        assertEquals(emptyMap(), Transport.boardingOptions(game.context, game.state, aaLand1))
        assertEquals(TransportRejection.NotEnoughMovement(6, 5), game.rejection(embark(aaLand1, aaShip1)))
    }

    @Test
    fun anAirportIsControlledThroughItsCityOrItsTerritory() {
        val game = game(emptyMap())
        val context = game.context
        val state = game.state

        assertTrue(Airfields.isControlledBy(context, state, hex(0, 0), Side.AXIS))
        assertFalse(Airfields.isControlledBy(context, state, hex(0, 0), Side.WESTERN_ALLIES))
        assertTrue(Airfields.isControlledBy(context, state, hex(2, 0), Side.AXIS), "airport without a city")
        assertFalse(Airfields.isControlledBy(context, state, hex(0, 5), Side.WESTERN_ALLIES), "an allied side's city")
        assertFalse(Airfields.isControlledBy(context, state, hex(1, 0), Side.AXIS), "no airport")
        val taken = state.withCityOwner(CityId("alfa"), BB)
        assertTrue(Airfields.isControlledBy(context, taken, hex(0, 0), Side.WESTERN_ALLIES))
    }

    // --- Elimination ---

    @Test
    fun whenTheCarrierFallsItsCargoFallsWithIt() {
        val game =
            game(
                mapOf(aaShip1 to hex(5, 1), aaShip2 to hex(5, 2)),
                rules = TransportWorld.advanced,
                aboard = mapOf(aaLand1 to aaShip1, aaLand2 to aaShip1),
            )

        val sunk = Transport.eliminateWithCargo(game.state, aaShip1)

        listOf(
            aaShip1,
            aaLand1,
            aaLand2,
        ).forEach { assertEquals(CounterLocation.Eliminated, sunk.state.locationOf(it)) }
        assertEquals(listOf(TransportEvent.CargoLost(aaShip1, listOf(aaLand1, aaLand2))), sunk.events)

        val empty = Transport.eliminateWithCargo(game.state, aaShip2)
        assertEquals(CounterLocation.Eliminated, empty.state.locationOf(aaShip2))
        assertEquals(CounterLocation.Aboard(aaShip1), empty.state.locationOf(aaLand1))
        assertEquals(emptyList(), empty.events)
    }

    // --- Turn log ---

    @Test
    fun closingTheTurnEmptiesTheTransportLog() {
        val game = game(mapOf(aaLand1 to hex(4, 1), aaShip1 to hex(5, 1)))
        game.play(embark(aaLand1, aaShip1))
        game.play(GameAction.EndPhase(Side.AXIS))
        game.play(GameAction.EndPhase(Side.AXIS))
        assertEquals(StandardRuleset.END, game.state.phase)
        assertFalse(game.state.transport.isEmpty, "the log lasts until the end phase closes")
        game.play(GameAction.EndPhase(Side.AXIS))

        assertTrue(game.state.transport.isEmpty)
        assertEquals(CounterLocation.Aboard(aaShip1), game.state.locationOf(aaLand1), "cargo stays aboard")
    }

    // --- Options for the interface and the AI ---

    @Test
    fun everyBoardingOptionIsAcceptedAndNoOtherCarrier() {
        val placed =
            mapOf(
                aaLand1 to hex(2, 1),
                aaLand2 to hex(0, 2),
                aaLand3 to hex(1, 0),
                aaShip1 to hex(5, 1),
                aaShip2 to hex(2, 3),
                aaPlane1 to hex(0, 0),
                counter(AA, 'A', 2) to hex(2, 0),
                bbLand1 to hex(7, 1),
            )
        for (rules in listOf(TransportWorld.classic, TransportWorld.advanced)) {
            val game = game(placed, rules)
            val carriers = listOf(aaShip1, aaShip2, aaPlane1, counter(AA, 'A', 2), bbLand1)
            for (cargo in listOf(aaLand1, aaLand2, aaLand3)) {
                val options = Transport.boardingOptions(game.context, game.state, cargo)
                options.forEach { (carrier, path) ->
                    TransportGame(game.context, game.state).play(embark(cargo, carrier, *path.toTypedArray()))
                }
                carriers.filter { it !in options }.forEach { carrier -> game.rejection(embark(cargo, carrier)) }
            }
            if (rules == TransportWorld.classic) {
                assertEquals(
                    listOf(hex(3, 1), hex(4, 1)),
                    Transport.boardingOptions(game.context, game.state, aaLand1)[aaShip1],
                )
            }
        }
    }

    @Test
    fun everyLandingOptionIsAcceptedAndNoOtherHex() {
        val game = game(mapOf(aaShip1 to hex(5, 1), aaLand2 to hex(4, 2)), aboard = mapOf(aaLand1 to aaShip1))
        val options = Transport.landingOptions(game.context, game.state, aaLand1)

        assertEquals(listOf(hex(6, 0), hex(4, 1), hex(6, 1)), options)
        hex(5, 1).neighbors().forEach { target ->
            val accepted = game.apply(disembark(aaLand1, target)) is ActionResult.Applied
            assertEquals(target in options, accepted, "$target")
        }
    }
}

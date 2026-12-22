package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.SampleCampaign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlacementInteractionTest {
    private val context = RealGames.context(RealGames.CLASSIC)
    private val start = GameEngine(context).start(SampleCampaign.SEED)
    private val side = start.activeSide
    private val interaction = PlacementInteraction(setOf(side))
    private val fresh = PlayLog.of(context, start)
    private val land = PlacementSelection(type = CounterType.LAND)

    private fun view(
        log: PlayLog,
        selection: PlacementSelection,
    ) = assertNotNull(PlacementView.of(log, selection))

    private fun apply(
        log: PlayLog,
        action: GameAction,
    ) = (log.apply(action) as PlayLog.Step.Applied).log

    /**
     * The next land counter placed on a hex where a counter of some type (the [PlacementSelection] returned) can
     * still go after it.
     */
    private fun placedOnSharedHex(): Triple<HexCoord, PlayLog, PlacementSelection> {
        val first = view(fresh, land)
        for (hex in first.targets.sorted()) {
            val log = apply(fresh, GameAction.PlaceCounter(side, first.picked!!, hex))
            for (type in CounterType.entries) {
                val next = PlacementSelection(type = type)
                if (hex in view(log, next).targets) return Triple(hex, log, next)
            }
        }
        error("No hex takes two counters")
    }

    @Test
    fun onlyTheSidesOfThePersonPlaceAndOnlyInAPlacementPhase() {
        assertTrue(interaction.canPlay(fresh))
        assertFalse(PlacementInteraction(setOf(Side.NEUTRAL)).canPlay(fresh))
        val (movementContext, atMovement) = RealGames.atMovement(RealGames.CLASSIC)
        assertFalse(PlacementInteraction(setOf(atMovement.activeSide)).canPlay(PlayLog.of(movementContext, atMovement)))
    }

    @Test
    fun withATypeChosenATapOnAHighlightedHexPlacesTheNextCounter() {
        val view = view(fresh, land)
        val hex = view.targets.first()

        val outcome = interaction.tap(fresh, view, land, hex, closeEnough = true)

        assertEquals(
            PlacementOutcome(land, PlacementEffect.Apply(GameAction.PlaceCounter(side, view.picked!!, hex))),
            outcome,
        )
    }

    @Test
    fun withATypeChosenATapOnAHexWithCountersPlacedInThePhasePlacesAnotherOne() {
        val (hex, log, next) = placedOnSharedHex()
        val view = view(log, next)

        val outcome = interaction.tap(log, view, next, hex, closeEnough = true)

        val effect = assertIs<PlacementEffect.Apply>(outcome.effect)
        assertEquals(GameAction.PlaceCounter(side, view.picked!!, hex), effect.action)
        assertTrue(view.picked !in log.placedThisPhase)
    }

    @Test
    fun withATypeChosenATapOutsideItsHexesDoesNothing() {
        val view = view(fresh, land)
        val outside =
            context.map.hexes
                .map { it.coord }
                .first { it !in view.targets }

        assertEquals(PlacementOutcome(land), interaction.tap(fresh, view, land, outside, closeEnough = true))
    }

    @Test
    fun withNothingChosenATapOnAHexWithCountersPlacedInThePhaseWithdrawsTheLastOne() {
        val (target, once, next) = placedOnSharedHex()
        val log = apply(once, GameAction.PlaceCounter(side, view(once, next).picked!!, target))
        val last = log.placedThisPhase.last()

        val outcome = interaction.tap(log, view(log, PlacementSelection.NONE), PlacementSelection.NONE, target, true)

        assertEquals(PlacementOutcome(PlacementSelection.NONE, PlacementEffect.Withdraw(last)), outcome)
        assertIs<CounterLocation.PendingDeployment>(log.withdraw(last).state.locationOf(last))
    }

    @Test
    fun withNothingChosenATapOnAHexWithoutPlacementsGoesToTheScreen() {
        val hex = HexCoord(0, 0)

        val outcome = interaction.tap(fresh, view(fresh, PlacementSelection.NONE), PlacementSelection.NONE, hex, true)

        assertEquals(PlacementOutcome(PlacementSelection.NONE), outcome)
    }

    @Test
    fun belowThePlayZoomATapThatWouldPlaceOnlyZoomsIn() {
        val view = view(fresh, land)
        val hex = view.targets.first()

        assertEquals(
            PlacementOutcome(land, PlacementEffect.ZoomTo(hex)),
            interaction.tap(fresh, view, land, hex, false),
        )
    }

    @Test
    fun tappingTheChosenTypeAgainOrGoingBackDropsIt() {
        assertEquals(PlacementSelection.NONE, interaction.pickType(land, CounterType.LAND))
        assertEquals(land, interaction.pickType(PlacementSelection.NONE, CounterType.LAND))
        assertEquals(PlacementSelection.NONE, interaction.cancel(land))
    }

    @Test
    fun theTrayShowsWhatTheRulesetOffersTheActiveSide() {
        val offered = context.ruleset.placements(context, start)

        val view = view(fresh, PlacementSelection.NONE)

        assertEquals(PlacementPhase.DEPLOYMENT, view.phase)
        assertEquals(offered.size, view.remaining)
        assertEquals(offered.size, view.nations.sumOf { it.count })
        assertEquals(view.nations.first().nation, view.nation)
        assertEquals(view.nations.first().count, view.groups.sumOf { it.count })
        assertTrue(view.canPlaceAutomatically)
        assertNull(view.picked)
        assertTrue(view.targets.isEmpty())
    }

    @Test
    fun theNextCounterOfTheChosenTypeIsTheFirstByIdWithItsHexes() {
        val view = view(fresh, land)
        val offered = context.ruleset.placements(context, start)
        val expected =
            offered.keys
                .filter {
                    context
                        .counter(
                            it,
                        )!!
                        .nation == view.nation &&
                        context.counter(it)!!.type == CounterType.LAND
                }.minBy { it.value }

        assertEquals(expected, view.picked)
        assertEquals(offered.getValue(expected).toSet(), view.targets)
    }

    @Test
    fun aTypeWithNothingLeftIsNotChosen() {
        var log = fresh
        for (place in AutoDeployment.placeActive(context, start)) log = apply(log, place)

        val view = view(log, land)

        assertEquals(0, view.remaining)
        assertEquals(PlacementPhase.DEPLOYMENT, view.phase, "with everything placed it is still the deployment")
        assertNull(view.type)
        assertNull(view.nation)
        assertFalse(view.canPlaceAutomatically)
    }

    @Test
    fun theReinforcementsOfferNoAutomaticPlacement() {
        val log = PlayLog.of(context, start, AutoDeployment.actions(context, start))

        val view = view(log, PlacementSelection.NONE)

        assertEquals(PlacementPhase.REINFORCEMENTS, view.phase)
        assertFalse(view.canPlaceAutomatically)
    }

    @Test
    fun aFirstPhaseWithNothingWaitingToBeDeployedIsNotTheDeployment() {
        // The first position of the turn sequence, as a ruleset with no deployment would start it.
        val noDeployment =
            start.copy(
                counters =
                    start.counters.mapValues { (_, location) ->
                        if (location is CounterLocation.PendingDeployment) CounterLocation.Reserve else location
                    },
            )

        assertEquals(PlacementPhase.DEPLOYMENT, PlacementPhase.of(context, start))
        assertEquals(PlacementPhase.REINFORCEMENTS, PlacementPhase.of(context, noDeployment))
    }

    @Test
    fun aTypeChosenHoldsOnlyWhileSomethingOfItIsLeftInThePhase() {
        assertEquals(land, interaction.current(fresh, land))

        var deployed = fresh
        for (place in AutoDeployment.placeActive(context, start)) deployed = apply(deployed, place)
        assertEquals(PlacementSelection.NONE, interaction.current(deployed, land), "used up")

        val (movementContext, atMovement) = RealGames.atMovement(RealGames.CLASSIC)
        val moving = PlayLog.of(movementContext, atMovement)
        assertEquals(PlacementSelection.NONE, interaction.current(moving, land), "a phase with no placements")
    }
}

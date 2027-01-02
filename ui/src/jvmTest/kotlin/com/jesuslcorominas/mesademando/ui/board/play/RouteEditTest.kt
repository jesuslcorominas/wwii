package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.movement.MovementRejection
import com.jesuslcorominas.mesademando.core.transport.TransportEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Editing the route of a move stop by stop, with the real board and both real rulesets. */
class RouteEditTest {
    /**
     * A land counter of the playing side on one shore of a real strait with a ship of its side in it
     * ([log]), a move [target] whose default route crosses the bridge, and a legal route to the same hex
     * by land ([byLand]).
     */
    private class BridgeCase(
        val log: PlayLog,
        val land: CounterId,
        val ship: CounterId,
        val target: MoveTarget,
        val byLand: List<HexCoord>,
    ) {
        val interaction = MoveInteraction(setOf(log.state.activeSide))
        val from: HexCoord get() = target.route.first()
    }

    private val bridge: BridgeCase by lazy { bridgeCase() }

    private fun own(
        context: GameContext,
        state: GameState,
        type: CounterType,
    ): List<CounterId> =
        state.counters.keys
            .filter { id ->
                val counter = context.counter(id) ?: return@filter false
                counter.type == type &&
                    state.sideOfOrNull(counter.nation) == state.activeSide &&
                    state.countersAboard(id).isEmpty() &&
                    state.locationOf(id) !is CounterLocation.Eliminated
            }.sortedBy { it.value }

    private fun bridgeCase(): BridgeCase {
        val (context, start) = RealGames.atMovement(RealGames.ADVANCED)
        val land = own(context, start, CounterType.LAND).first { start.locationOf(it) is CounterLocation.OnMap }
        val ship = own(context, start, CounterType.NAVAL).first()
        val side = start.activeSide
        for (strait in context.map.hexes.filter { it.strait != null }) {
            if (start.countersAt(strait.coord).isNotEmpty()) continue
            val (a, b) = context.map.straitShores(strait.coord) ?: continue
            for (from in listOf(a, b)) {
                if (start.countersAt(from).isNotEmpty()) continue
                val alone = start.withCounter(land, CounterLocation.OnMap(from))
                val state = alone.withCounter(ship, CounterLocation.OnMap(strait.coord))
                val log = PlayLog.of(context, state)
                val byLandReach = Movement.reachable(context, alone, land) ?: continue
                val options = MoveOptions.of(context, state, land) ?: continue
                for (target in options.targets.values) {
                    if (target.kind != TargetKind.MOVE || target.route.size < 3) continue
                    val result = log.preview(target.action) as? ActionResult.Applied ?: continue
                    if (result.events.none { it is TransportEvent.StraitCrossed }) continue
                    val byLand = byLandReach.pathTo(target.hex) ?: continue
                    if (log.preview(GameAction.MoveCounter(side, land, byLand)) !is ActionResult.Applied) continue
                    return BridgeCase(log, land, ship, target, byLand)
                }
            }
        }
        error("no real strait with a bridge and a route by land")
    }

    private fun BridgeCase.preview(): Selection.Preview {
        val picked = interaction.tap(log, Selection.None, from, closeEnough = true).selection
        return assertIs<Selection.Preview>(interaction.tap(log, picked, target.hex, closeEnough = true).selection)
    }

    private fun BridgeCase.editing(): Selection.EditRoute =
        assertIs<Selection.EditRoute>(interaction.editRoute(log, preview()).selection)

    private fun pathOf(selection: Selection): List<HexCoord> =
        (assertNotNull(selection.previewOrNull()).target.action as GameAction.MoveCounter).path

    /** Plays [selection] through «Move» (and the war dialog, if any) and returns the action played. */
    private fun MoveInteraction.played(selection: Selection): GameAction {
        var outcome = confirm(selection)
        if (outcome.selection is Selection.ConfirmWar) outcome = confirm(outcome.selection)
        return assertIs<Effect.Apply>(outcome.effect).action
    }

    @Test
    fun changeRouteStartsFromThePreviewOfAMoveWithItsOwnRouteAndNoStop() {
        val preview = bridge.preview()

        assertTrue(bridge.interaction.canEditRoute(preview))
        val edit = assertIs<Selection.EditRoute>(bridge.interaction.editRoute(bridge.log, preview).selection)

        assertEquals(preview, edit.original)
        assertTrue(edit.edit.stops.isEmpty())
        assertEquals(preview.target.action, edit.preview.target.action)
        assertEquals(bridge.target.hex, edit.edit.destination)
        assertTrue(edit.edit.waypoints.isNotEmpty())
        assertFalse(bridge.target.hex in edit.edit.waypoints, "the destination plays, it is not a stop")

        // Not for boarding nor landing, nor without a preview.
        val embark = preview.copy(target = preview.target.copy(kind = TargetKind.EMBARK))
        assertFalse(bridge.interaction.canEditRoute(embark))
        assertSame(embark, bridge.interaction.editRoute(bridge.log, embark).selection)
        assertFalse(bridge.interaction.canEditRoute(preview.picked))
    }

    @Test
    fun aStopRebuildsTheRouteRemovingItGoesBackAndCancelReturnsToThePreview() {
        val edit = bridge.editing()
        val stop = bridge.byLand.first()

        val stopped = assertIs<Selection.EditRoute>(bridge.interaction.tap(bridge.log, edit, stop, true).selection)

        assertEquals(listOf(stop), stopped.edit.stops)
        assertNull(stopped.refusal)
        val path = pathOf(stopped)
        assertEquals(stop, path.first())
        assertEquals(bridge.target.hex, path.last())
        assertEquals(bridge.log.preview(stopped.preview.target.action), stopped.preview.result)
        assertEquals(listOf(bridge.from) + path, stopped.preview.target.route)

        val removed = assertIs<Selection.EditRoute>(bridge.interaction.removeStop(bridge.log, stopped).selection)
        assertTrue(removed.edit.stops.isEmpty())
        assertEquals(pathOf(edit), pathOf(removed))

        assertEquals(edit.original, bridge.interaction.cancel(stopped).selection)
        // Without stops, «Remove stop» changes nothing.
        assertEquals(pathOf(edit), pathOf(bridge.interaction.removeStop(bridge.log, edit).selection))
    }

    @Test
    fun whileEditingTheBoardHighlightsTheNextStopsRingsTheChosenOnesAndDrawsTheEditedRoute() {
        val edit = bridge.editing()
        val stop = bridge.byLand.first()
        val stopped = bridge.interaction.tap(bridge.log, edit, stop, true).selection as Selection.EditRoute

        val view = SelectionView.of(bridge.log.context, bridge.log.state, stopped)

        val destination = stopped.edit.destination
        val inZone = stopped.preview.target.stopsInEnemyZone
        assertEquals(stopped.edit.waypoints + if (inZone) emptySet() else setOf(destination), view.highlights.reach)
        assertEquals(if (inZone) setOf(destination) else emptySet(), view.highlights.zoneOfControl)
        assertEquals(setOf(bridge.from, stop), view.highlights.selected)
        assertEquals(stopped.preview.target.route, assertNotNull(view.preview).route)
        assertNotNull(view.preview.ghost)
    }

    @Test
    fun aStopWithoutRouteToTheDestinationIsRefusedAndAnotherHexChangesNothing() {
        val edit = bridge.editing()

        val refused =
            edit.edit.waypoints.firstNotNullOfOrNull { hex ->
                (bridge.interaction.tap(bridge.log, edit, hex, true).selection as Selection.EditRoute)
                    .takeIf { it.refusal != null }
            }

        val refusal = assertNotNull(assertNotNull(refused, "some stop leaves the destination out of reach").refusal)
        assertNull(refusal.reason, "no continuation reaches the destination")
        assertEquals(edit.edit.stops, refused.edit.stops)
        assertEquals(pathOf(edit), pathOf(refused))

        val elsewhere =
            bridge.log.context.map.hexes
                .map { it.coord }
                .first { it != edit.edit.destination && it !in edit.edit.waypoints }
        assertSame(edit, bridge.interaction.tap(bridge.log, edit, elsewhere, true).selection)
        // Below the play zoom a stop only zooms in.
        val far = bridge.interaction.tap(bridge.log, edit, bridge.byLand.first(), closeEnough = false)
        assertSame(edit, far.selection)
        assertEquals(Effect.ZoomTo(bridge.byLand.first()), far.effect)
    }

    @Test
    fun tappingTheDestinationOrMovePlaysTheEditedRoute() {
        val edit = bridge.editing()
        val stopped =
            bridge.interaction
                .tap(
                    bridge.log,
                    edit,
                    bridge.byLand.first(),
                    true,
                ).selection as Selection.EditRoute

        val tapped = bridge.interaction.tap(bridge.log, stopped, bridge.target.hex, true)
        val confirmed = bridge.interaction.confirm(stopped)

        assertEquals(confirmed, tapped)
        when (val selection = confirmed.selection) {
            is Selection.ConfirmWar -> {
                assertEquals(stopped, selection.back)
                assertEquals(stopped, bridge.interaction.cancel(selection).selection)
            }
            else -> assertEquals(Effect.Apply(stopped.preview.target.action), confirmed.effect)
        }
        assertEquals(stopped.preview.target.action, bridge.interaction.played(stopped))
    }

    @Test
    fun anEditedRouteThatBringsANationIntoTheWarAsksFirstAndCancellingGoesBackToTheEdit() {
        val (context, start) = RealGames.atMovement(RealGames.CLASSIC)
        val log = PlayLog.of(context, start)
        val interaction = MoveInteraction(setOf(start.activeSide))
        val preview =
            assertNotNull(
                own(context, start, CounterType.LAND).firstNotNullOfOrNull { id ->
                    val hex = (start.locationOf(id) as? CounterLocation.OnMap)?.hex ?: return@firstNotNullOfOrNull null
                    val picked = interaction.tap(log, Selection.None, hex, true).selection as? Selection.Picked
                    picked?.options?.targets?.values?.firstNotNullOfOrNull { target ->
                        (interaction.tap(log, picked, target.hex, true).selection as? Selection.Preview)
                            ?.takeIf { it.newWars.isNotEmpty() && interaction.canEditRoute(it) }
                    }
                },
                "some move of turn 1 can only be made invading",
            )
        val edit = assertIs<Selection.EditRoute>(interaction.editRoute(log, preview).selection)
        assertEquals(preview.newWars, edit.preview.newWars)

        val asking = interaction.tap(log, edit, edit.edit.destination, true)
        val dialog = assertIs<Selection.ConfirmWar>(asking.selection)
        assertEquals(Effect.Nothing, asking.effect)
        assertEquals(edit, dialog.back)

        assertEquals(edit, interaction.cancel(dialog).selection)
        assertEquals(Outcome(Selection.None, Effect.Apply(edit.preview.target.action)), interaction.confirm(dialog))
        // The dialog of a plain preview still goes back to that preview.
        assertEquals(preview, interaction.cancel(interaction.confirm(preview).selection).selection)
    }

    @Test
    fun withStopsAlongTheLandRouteTheMoveReachesTheSameHexWithoutUsingTheBridge() {
        assertTrue(
            bridge.log
                .preview(bridge.target.action)
                .let {
                    it as ActionResult.Applied
                }.events
                .any { it is TransportEvent.StraitCrossed },
        )
        var selection: Selection = bridge.editing()
        for (stop in bridge.byLand.dropLast(1)) {
            selection = bridge.interaction.tap(bridge.log, selection, stop, true).selection
            assertNull((selection as Selection.EditRoute).refusal, "$stop")
        }

        assertTrue(crossesBridge(bridge.preview()), "the panel says the default route uses the bridge")
        assertFalse(crossesBridge(selection), "and says nothing once the route goes by land")
        val action = assertIs<GameAction.MoveCounter>(bridge.interaction.played(selection))

        assertEquals(bridge.byLand, action.path)
        val moved = assertIs<ActionResult.Applied>(bridge.log.preview(action))
        assertTrue(moved.events.none { it is TransportEvent.StraitCrossed })
        assertEquals(bridge.log.state.transport.bridgeCrossings, moved.state.transport.bridgeCrossings)
        assertEquals(CounterLocation.OnMap(bridge.target.hex), moved.state.locationOf(bridge.land))
    }

    @Test
    fun whenTheEngineRejectsTheRouteTheStopIsRefusedWithItsReason() {
        val edit = bridge.editing()
        val shore = pathOf(edit).first { it !in bridge.from.neighbors() }
        val across =
            assertIs<Selection.EditRoute>(bridge.interaction.tap(bridge.log, edit, shore, true).selection)
        assertNull(across.refusal)
        val next = across.edit.waypoints.first()

        // The ship lets no more counters across this turn: the leg over the strait is no longer legal.
        val limit =
            bridge.log.context.ruleset.config.transport.straitBridge!!
                .countersPerTurn
        val state = bridge.log.state
        val spent = state.copy(transport = state.transport.copy(bridgeCrossings = mapOf(bridge.ship to limit)))
        val refused = bridge.interaction.tap(PlayLog.of(bridge.log.context, spent), across, next, true).selection

        val refusal = assertNotNull(assertIs<Selection.EditRoute>(refused).refusal)
        assertEquals(next, refusal.stop)
        assertEquals(MovementRejection.NotAdjacent(bridge.from, shore), refusal.reason)
        assertEquals(across.edit.stops, refused.edit.stops)
    }

    @Test
    fun everyLegalRouteToADestinationCanBeBuiltStopByStop() {
        val (context, start) = RealGames.atMovement(RealGames.CLASSIC)
        val log = PlayLog.of(context, start)
        val interaction = MoveInteraction(setOf(start.activeSide))
        val land = own(context, start, CounterType.LAND).first { MoveOptions.canAct(context, start, it) }
        val from = (start.locationOf(land) as CounterLocation.OnMap).hex
        val options = assertNotNull(MoveOptions.of(context, start, land))
        val allowance =
            context.ruleset.config.movement
                .factorOf(CounterType.LAND)

        /** Every legal route of [land] to [destination], by neighbours and within the allowance. */
        fun routesTo(destination: HexCoord): List<List<HexCoord>> {
            val routes = ArrayList<List<HexCoord>>()

            fun walk(path: List<HexCoord>) {
                val at = path.lastOrNull() ?: from
                if (at == destination) {
                    val action = GameAction.MoveCounter(start.activeSide, land, path)
                    if (log.preview(action) is ActionResult.Applied) routes += path
                    return
                }
                if (path.size == allowance) return
                for (next in at.neighbors()) {
                    if (next !in context.map || next == from || next in path) continue
                    walk(path + next)
                }
            }
            walk(emptyList())
            return routes
        }

        val (target, routes) =
            assertNotNull(
                options.targets.values
                    .filter { it.kind == TargetKind.MOVE }
                    .sortedBy { it.route.size }
                    .firstNotNullOfOrNull { target ->
                        routesTo(target.hex).takeIf { it.size > 1 }?.let { target to it }
                    },
                "some destination with several legal routes",
            )

        val picked = interaction.tap(log, Selection.None, from, true).selection
        val preview = interaction.tap(log, picked, target.hex, true).selection
        val edit = assertIs<Selection.EditRoute>(interaction.editRoute(log, preview).selection)
        for (route in routes) {
            var selection: Selection = edit
            for (stop in route.dropLast(1)) {
                selection = interaction.tap(log, selection, stop, true).selection
                assertNull((selection as Selection.EditRoute).refusal, "$route at $stop")
            }
            assertEquals(route, pathOf(selection), "$route")
        }
    }
}

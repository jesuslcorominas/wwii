package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SelectionViewTest {
    private val game = RealGames.atMovement(RealGames.CLASSIC)
    private val context = game.first
    private val start = game.second
    private val log = PlayLog.of(context, start)
    private val interaction = MoveInteraction(setOf(start.activeSide))

    private fun own(state: GameState): List<CounterId> =
        state.counters.keys
            .filter { id ->
                state.locationOf(id) is CounterLocation.OnMap &&
                    state.sideOfOrNull(context.counter(id)!!.nation) == state.activeSide
            }.sortedBy { id -> id.value }

    private fun hexOf(
        state: GameState,
        id: CounterId,
    ) = (state.locationOf(id) as CounterLocation.OnMap).hex

    @Test
    fun nothingSelectedDrawsNothing() {
        assertEquals(SelectionView.NONE, SelectionView.of(context, start, Selection.None))
    }

    @Test
    fun aSelectedCounterShowsItsHexAndItsTargetsByKind() {
        val id =
            own(start).first {
                MoveOptions
                    .of(context, start, it)
                    ?.targets
                    ?.values
                    ?.any { t -> t.stopsInEnemyZone } ==
                    true
            }
        val picked = assertIs<Selection.Picked>(interaction.tap(log, Selection.None, hexOf(start, id), true).selection)

        val view = SelectionView.of(context, start, picked)

        assertEquals(setOf(hexOf(start, id)), view.highlights.selected)
        val targets = picked.options.targets.values
        assertEquals(targets.filter { it.stopsInEnemyZone }.map { it.hex }.toSet(), view.highlights.zoneOfControl)
        assertEquals(targets.filter { !it.stopsInEnemyZone }.map { it.hex }.toSet(), view.highlights.reach)
        assertTrue(view.highlights.landing.isEmpty())
        assertNull(view.preview)
    }

    @Test
    fun aPreviewDrawsTheRouteAndTheCounterAtItsEnd() {
        val id = own(start).first { MoveOptions.of(context, start, it)?.isEmpty == false }
        val picked = assertIs<Selection.Picked>(interaction.tap(log, Selection.None, hexOf(start, id), true).selection)
        val target =
            picked.options.targets.values
                .first()
        val preview = assertIs<Selection.Preview>(interaction.tap(log, picked, target.hex, true).selection)

        val shown = assertNotNull(SelectionView.of(context, start, preview).preview)

        assertEquals(target.route, shown.route)
        assertEquals(context.counter(id)!!.nation, shown.ghost?.nation)
    }

    @Test
    fun theCarrierCanBePickedAgainFromTheListAfterTheCargo() {
        val (cargo, embark) =
            own(start).firstNotNullOf { id ->
                MoveOptions
                    .of(context, start, id)
                    ?.targets
                    ?.values
                    ?.firstOrNull { it.kind == TargetKind.EMBARK }
                    ?.let { target -> id to target }
            }
        val boarded = assertIs<PlayLog.Step.Applied>(log.apply(embark.action)).log
        val stack = assertIs<Selection.Picked>(interaction.tap(boarded, Selection.None, embark.hex, true).selection)
        val carrier = assertNotNull(stack.carrier)

        val landing = interaction.pickCargo(boarded, stack, cargo).selection
        assertTrue(
            SelectionView
                .of(context, boarded.state, landing)
                .highlights.landing
                .isNotEmpty() ||
                (landing as Selection.Picked).options.isEmpty,
        )

        val again = assertIs<Selection.Picked>(interaction.pickCarrier(boarded, landing).selection)
        assertEquals(carrier, again.counter)
        assertEquals(listOf(cargo), again.cargo)
    }
}

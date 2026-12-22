package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.ui.board.CounterStack
import com.jesuslcorominas.mesademando.ui.board.GameLayers
import com.jesuslcorominas.mesademando.ui.board.RealData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The states DESIGN marks on a counter, derived from a real game after real moves. */
class CounterStatesTest {
    private val game = RealGames.atMovement(RealGames.CLASSIC)
    private val context = game.first
    private val start = game.second

    private fun stackAt(
        state: GameState,
        hex: HexCoord,
    ): CounterStack =
        assertNotNull(GameLayers.of(context, state, RealData.board.mapLayers).stacks.firstOrNull { it.coord == hex })

    private fun own(state: GameState): List<CounterId> =
        state.counters.keys
            .filter { id ->
                state.locationOf(id) is CounterLocation.OnMap &&
                    state.sideOfOrNull(context.counter(id)!!.nation) == state.activeSide
            }.sortedBy { id -> id.value }

    private fun firstTarget(predicate: (MoveTarget) -> Boolean): Pair<CounterId, MoveTarget> =
        own(start).firstNotNullOf { id ->
            MoveOptions
                .of(context, start, id)
                ?.targets
                ?.values
                ?.firstOrNull(predicate)
                ?.let { target -> id to target }
        }

    @Test
    fun aCounterThatMovedIsMarkedAndOneThatStoppedInAZoneMustFight() {
        val (id, target) = firstTarget { it.stopsInEnemyZone }
        assertFalse(stackAt(start, (start.locationOf(id) as CounterLocation.OnMap).hex).moved)

        val log = assertIs<PlayLog.Step.Applied>(PlayLog.of(context, start).apply(target.action)).log
        val stack = stackAt(log.state, target.hex)

        assertTrue(stack.moved)
        assertTrue(stack.mustFight)
        assertEquals(0, stack.aboard)
    }

    @Test
    fun aCarrierShowsHowManyCountersItCarries() {
        val (_, embark) = firstTarget { it.kind == TargetKind.EMBARK }
        assertEquals(0, stackAt(start, embark.hex).aboard)

        val log = assertIs<PlayLog.Step.Applied>(PlayLog.of(context, start).apply(embark.action)).log
        val carrier = stackAt(log.state, embark.hex)

        assertEquals(1, carrier.aboard)
        assertFalse(carrier.moved, "the carrier can still sail")
    }
}

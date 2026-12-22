package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.DiplomaticBelligerence
import com.jesuslcorominas.mesademando.core.transport.Transport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoveOptionsTest {
    private fun ownOnMap(
        context: GameContext,
        state: GameState,
    ): List<CounterId> =
        state.counters.entries
            .filter { (id, location) ->
                location is CounterLocation.OnMap &&
                    state.sideOfOrNull(context.counter(id)!!.nation) == state.activeSide
            }.map { it.key }
            .sortedBy { it.value }

    private fun hexOf(
        state: GameState,
        id: CounterId,
    ) = (state.locationOf(id) as CounterLocation.OnMap).hex

    /** A path of neighbours from [from] towards [to], always to the neighbour closest to it. */
    private fun straightPath(
        from: HexCoord,
        to: HexCoord,
    ): List<HexCoord> {
        val path = ArrayList<HexCoord>()
        var at = from
        while (at != to) {
            at = at.neighbors().minWith(compareBy<HexCoord> { it.distanceTo(to) }.thenBy { it })
            path += at
        }
        return path
    }

    /** Every target is applied by the engine; every hex not offered within the allowance is refused. */
    private fun checkAgainstEngine(
        context: GameContext,
        state: GameState,
    ) {
        val engine = GameEngine(context)
        val side = state.activeSide
        var checked = 0
        for (id in ownOnMap(context, state)) {
            val options = MoveOptions.of(context, state, id) ?: continue
            for (target in options.targets.values) {
                assertIs<ActionResult.Applied>(engine.apply(state, target.action), "$id ${target.kind} ${target.hex}")
                assertEquals(options.from, target.route.first())
                assertEquals(target.hex, target.route.last())
                checked++
            }
            val from = hexOf(state, id)
            val allowance =
                context.ruleset.config.movement
                    .factorOf(context.counter(id)!!.type)
            for (hex in context.map.hexes.map { it.coord }) {
                if (hex == from || hex in options.targets || hex.distanceTo(from) > allowance) continue
                val move = GameAction.MoveCounter(side, id, straightPath(from, hex))
                assertIs<ActionResult.Rejected>(engine.apply(state, move), "$id to $hex is not offered")
            }
            for (carrier in state.counters.keys) {
                val at = (state.locationOf(carrier) as? CounterLocation.OnMap)?.hex ?: continue
                if (at in options.targets || carrier == id || !at.isAdjacentTo(from)) continue
                assertIs<ActionResult.Rejected>(
                    engine.apply(state, GameAction.Embark(side, id, carrier)),
                    "$id aboard $carrier is not offered",
                )
            }
        }
        assertTrue(checked > 100, "a real number of options checked: $checked")
    }

    @Test
    fun everyOptionOfTheClassicGameIsLegalAndNothingElseIsOffered() {
        val (context, state) = RealGames.atMovement(RealGames.CLASSIC)
        checkAgainstEngine(context, state)
    }

    @Test
    fun everyOptionOfTheAdvancedGameIsLegalAndNothingElseIsOffered() {
        val (context, state) = RealGames.atMovement(RealGames.ADVANCED)
        checkAgainstEngine(context, state)
    }

    @Test
    fun aRouteOnlyBringsANationIntoTheWarWhenThereIsNoOtherWay() {
        for (ruleset in listOf(RealGames.CLASSIC, RealGames.ADVANCED)) {
            val (context, state) = RealGames.atMovement(ruleset)
            val engine = GameEngine(context)
            val peaceful = DiplomaticBelligerence.withoutNewWars()
            var invasions = 0
            for (id in ownOnMap(context, state)) {
                val options = MoveOptions.of(context, state, id) ?: continue
                val calm = Transport.reachable(context, state, id, peaceful)
                for (target in options.targets.values.filter { it.kind == TargetKind.MOVE }) {
                    val applied = assertIs<ActionResult.Applied>(engine.apply(state, target.action))
                    val atWar = applied.events.any { it is DiplomacyEvent.NationEnteredWar }
                    if (atWar) invasions++
                    assertEquals(calm?.contains(target.hex) != true, atWar, "$ruleset $id ${target.hex}")
                }
            }
            assertTrue(invasions > 0, "turn 1 of $ruleset has moves that invade")
        }
    }

    @Test
    fun aCounterAboardOffersTheCoastsTheEngineAcceptsAndItsCarrierMovesWithIt() {
        for (ruleset in listOf(RealGames.CLASSIC, RealGames.ADVANCED)) {
            val (context, start) = RealGames.atMovement(ruleset)
            val engine = GameEngine(context)
            val (cargo, embark) =
                assertNotNull(
                    ownOnMap(context, start).firstNotNullOfOrNull { id ->
                        MoveOptions
                            .of(context, start, id)
                            ?.targets
                            ?.values
                            ?.firstOrNull { it.kind == TargetKind.EMBARK }
                            ?.let { id to it }
                    },
                    "$ruleset: some land counter can go aboard on turn 1",
                )
            val state = (engine.apply(start, embark.action) as ActionResult.Applied).state
            val carrier = (state.locationOf(cargo) as CounterLocation.Aboard).carrier

            val aboard = assertNotNull(MoveOptions.of(context, state, cargo))
            assertEquals(hexOf(state, carrier), aboard.from)
            assertEquals(Transport.landingOptions(context, state, cargo).toSet(), aboard.targets.keys)
            for (target in aboard.targets.values) {
                assertEquals(TargetKind.DISEMBARK, target.kind)
                assertIs<ActionResult.Applied>(engine.apply(state, target.action))
            }
            for (hex in aboard.from.neighbors().filter { it in context.map && it !in aboard.targets }) {
                assertIs<ActionResult.Rejected>(engine.apply(state, GameAction.Disembark(state.activeSide, cargo, hex)))
            }

            val carried = MoveOptions.of(context, state, carrier)
            carried?.targets?.values?.forEach {
                assertEquals(TargetKind.MOVE, it.kind)
                assertIs<ActionResult.Applied>(engine.apply(state, it.action), "$carrier to ${it.hex}")
            }
            if (context.counter(carrier)!!.type == CounterType.AIR) {
                assertEquals(Transport.reachable(context, state, carrier)?.destinations?.keys, carried?.targets?.keys)
            }
        }
    }

    @Test
    fun aCounterOffTheBoardHasNoOptions() {
        val (context, state) = RealGames.atMovement(RealGames.CLASSIC)
        val reserve =
            state.counters.entries
                .first { it.value == CounterLocation.Reserve }
                .key

        assertNull(MoveOptions.of(context, state, reserve))
    }
}

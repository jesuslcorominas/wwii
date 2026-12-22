package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.DiplomaticBelligerence
import com.jesuslcorominas.mesademando.core.movement.MovementEvent
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.transport.Transport

/** What a tap on a target does with the selected counter. */
enum class TargetKind {
    /** Moves the counter (with its cargo, if it carries any). */
    MOVE,

    /** Puts the land counter aboard the carrier on the target hex, walking to it first if needed. */
    EMBARK,

    /** Takes the counter off its carrier onto the target hex. */
    DISEMBARK,
}

/**
 * One hex the selected counter can be sent to: the [action] that does it, the [route] to draw (from the
 * hex the counter is on to [hex], both included) and whether it stops there in an enemy zone of control.
 */
data class MoveTarget(
    val hex: HexCoord,
    val kind: TargetKind,
    val action: GameAction,
    val route: List<HexCoord>,
    val stopsInEnemyZone: Boolean,
)

/**
 * Everything [counter] can do now, from the queries of `core` alone: where it can move
 * ([Transport.reachable]), the carriers it can go aboard ([Transport.boardingOptions]) and, aboard a
 * carrier, where it can get off ([Transport.landingOptions]). The interface decides no rule: every
 * target is accepted by the engine, and no other hex is offered.
 *
 * When a hex can be reached both with and without bringing a nation into the war, the route offered is
 * the one that does not (searched with `withoutNewWars`), even if the other is cheaper.
 */
class MoveOptions(
    val counter: CounterId,
    /** Hex the counter stands on, or the carrier's if it is aboard one. */
    val from: HexCoord,
    val targets: Map<HexCoord, MoveTarget>,
) {
    val isEmpty: Boolean get() = targets.isEmpty()

    operator fun get(hex: HexCoord): MoveTarget? = targets[hex]

    companion object {
        private val peaceful = DiplomaticBelligerence.withoutNewWars()

        /**
         * Whether [counter] can do something in the movement phase of [state]: a target of its own or, for a
         * carrier, cargo that can get off. A counter that cannot is not selected and is not pending.
         */
        fun canAct(
            context: GameContext,
            state: GameState,
            counter: CounterId,
        ): Boolean {
            val options = of(context, state, counter) ?: return false
            return !options.isEmpty || state.countersAboard(counter).any { of(context, state, it)?.isEmpty == false }
        }

        /** The options of [counter] in [state], or null if it is not on the board nor aboard a carrier on it. */
        fun of(
            context: GameContext,
            state: GameState,
            counter: CounterId,
        ): MoveOptions? {
            val side = context.counter(counter)?.nation?.let(state::sideOfOrNull) ?: return null
            return when (val location = state.locationOf(counter)) {
                is CounterLocation.OnMap -> onMap(context, state, counter, side, location.hex)
                is CounterLocation.Aboard -> aboard(context, state, counter, side, location.carrier)
                else -> null
            }
        }

        private fun onMap(
            context: GameContext,
            state: GameState,
            counter: CounterId,
            side: Side,
            from: HexCoord,
        ): MoveOptions {
            val targets = LinkedHashMap<HexCoord, MoveTarget>()
            val full = Transport.reachable(context, state, counter)
            if (full != null) {
                val calm = Transport.reachable(context, state, counter, peaceful)
                for ((hex, reached) in full.destinations) {
                    val path = calm?.pathTo(hex) ?: full.pathTo(hex) ?: continue
                    targets[hex] =
                        MoveTarget(
                            hex = hex,
                            kind = TargetKind.MOVE,
                            action = GameAction.MoveCounter(side, counter, path),
                            route = listOf(from) + path,
                            stopsInEnemyZone = reached.entersEnemyZone,
                        )
                }
            }
            val boarding = Transport.boardingOptions(context, state, counter)
            if (boarding.isNotEmpty()) {
                val calm = Transport.boardingOptions(context, state, counter, peaceful)
                for ((carrier, fullPath) in boarding) {
                    val hex = (state.locationOf(carrier) as? CounterLocation.OnMap)?.hex ?: continue
                    val path = calm[carrier] ?: fullPath
                    targets[hex] =
                        MoveTarget(
                            hex = hex,
                            kind = TargetKind.EMBARK,
                            action = GameAction.Embark(side, counter, carrier, path),
                            route = listOf(from) + path + hex,
                            stopsInEnemyZone = false,
                        )
                }
            }
            return MoveOptions(counter, from, targets)
        }

        private fun aboard(
            context: GameContext,
            state: GameState,
            counter: CounterId,
            side: Side,
            carrier: CounterId,
        ): MoveOptions? {
            val from = (state.locationOf(carrier) as? CounterLocation.OnMap)?.hex ?: return null
            val engine = GameEngine(context)
            val targets =
                Transport.landingOptions(context, state, counter).associateWith { hex ->
                    val action = GameAction.Disembark(side, counter, hex)
                    // A few hexes at most: the engine says whether landing there forces a combat.
                    val landed = engine.apply(state, action) as? ActionResult.Applied
                    MoveTarget(
                        hex = hex,
                        kind = TargetKind.DISEMBARK,
                        action = action,
                        route = listOf(from, hex),
                        stopsInEnemyZone = landed?.events?.any { it is MovementEvent.ZoneOfControlEntered } == true,
                    )
                }
            return MoveOptions(counter, from, targets)
        }
    }
}

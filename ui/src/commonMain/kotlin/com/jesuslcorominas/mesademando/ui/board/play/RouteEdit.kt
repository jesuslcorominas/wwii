package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.DiplomaticBelligerence
import com.jesuslcorominas.mesademando.core.movement.Reach
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.transport.Transport

/**
 * The route of a move being edited stop by stop: the fixed [legs] (each one ends on a stop the player
 * chose), the hexes that can be the next stop ([waypoints]) and the [target] played now, whose route is
 * the legs followed by the cheapest continuation to its hex. Everything comes from the queries of `core`
 * ([Transport.reachableVia]) and every target is accepted by the engine in a dry run.
 */
class RouteEdit private constructor(
    val counter: CounterId,
    val target: MoveTarget,
    val legs: List<List<HexCoord>>,
    private val reach: Reach,
    /** The same continuation without bringing nations into the war, if it has one. */
    private val calm: Reach?,
) {
    /** The hex the move ends on: the destination of the preview the edit started from. */
    val destination: HexCoord get() = target.hex

    /** The stops chosen so far, in order. */
    val stops: List<HexCoord> get() = legs.map { it.last() }

    /** Hexes that can be the next stop: the counter can go through them after the legs and keep moving. */
    val waypoints: Set<HexCoord> get() = reach.waypoints - destination

    /**
     * The route with [hex] as one more stop, or why not. [hex] must be one of the [waypoints]. The leg to it
     * is the single step from the last stop when the engine takes it (so any legal route can be built hex
     * by hex), and otherwise the cheapest path to it.
     */
    fun withStop(
        log: PlayLog,
        hex: HexCoord,
    ): Built {
        if (hex !in waypoints) return Built.Refused(RouteRefusal(hex, null))
        val step = build(log, counter, target, legs + listOf(listOf(hex)), hex)
        if (step is Built.Ok) return step
        // As for the rest of the route, a leg that brings no nation into the war is preferred.
        val cheapest = calm?.takeIf { hex in it.waypoints }?.pathTo(hex) ?: reach.pathTo(hex)
        val leg = cheapest?.drop(legs.sumOf { it.size }) ?: return step
        if (leg.size == 1) return step
        return build(log, counter, target, legs + listOf(leg), hex)
    }

    /** The route without its last stop; the same route if it has none. */
    fun withoutLastStop(log: PlayLog): Built =
        if (legs.isEmpty()) Built.Ok(this, null) else build(log, counter, target, legs.dropLast(1), stops.last())

    /** The result of building a route: the edit and the engine's dry run of its target, or a refusal. */
    sealed interface Built {
        /** [edit] and the engine's [result] of its target (null when nothing changed). */
        data class Ok(
            val edit: RouteEdit,
            val result: ActionResult.Applied?,
        ) : Built

        data class Refused(
            val refusal: RouteRefusal,
        ) : Built
    }

    companion object {
        private val peaceful = DiplomaticBelligerence.withoutNewWars()

        /** The edit of [target] (a move of [counter]) with no stop yet: its route is the default one again. */
        fun start(
            log: PlayLog,
            counter: CounterId,
            target: MoveTarget,
        ): Built = build(log, counter, target, emptyList(), target.hex)

        /**
         * The route along [legs] and on to the destination of [target], preferring a continuation that
         * brings no nation into the war (as [MoveOptions] does). Refused, naming [stop], when the legs are no
         * longer a legal start of a move, when no continuation reaches the destination or when the engine
         * rejects the route.
         */
        private fun build(
            log: PlayLog,
            counter: CounterId,
            target: MoveTarget,
            legs: List<List<HexCoord>>,
            stop: HexCoord,
        ): Built {
            val context = log.context
            val state = log.state
            val side =
                (target.action as? GameAction.MoveCounter)?.side ?: return Built.Refused(RouteRefusal(stop, null))
            val prefix = legs.flatten()
            val full =
                Transport.reachableVia(context, state, counter, prefix)
                    ?: return Built.Refused(RouteRefusal(stop, rejectionOf(log, side, counter, prefix)))
            val calm = Transport.reachableVia(context, state, counter, prefix, peaceful)
            val destination = target.hex
            val path =
                calm?.takeIf { destination in it }?.pathTo(destination)
                    ?: full.takeIf { destination in it }?.pathTo(destination)
                    ?: return Built.Refused(RouteRefusal(stop, null))
            val action = GameAction.MoveCounter(side, counter, path)
            val result =
                when (val dry = log.preview(action)) {
                    is ActionResult.Applied -> dry
                    is ActionResult.Rejected -> return Built.Refused(RouteRefusal(stop, dry.reason))
                }
            val edited =
                target.copy(
                    action = action,
                    route = listOf(target.route.first()) + path,
                    stopsInEnemyZone = full.destinations.getValue(destination).entersEnemyZone,
                )
            return Built.Ok(RouteEdit(counter, edited, legs, full, calm), result)
        }

        /** Why the engine rejects moving along [prefix], or null if it does not. */
        private fun rejectionOf(
            log: PlayLog,
            side: Side,
            counter: CounterId,
            prefix: List<HexCoord>,
        ): Rejection? {
            if (prefix.isEmpty()) return null
            return (log.preview(GameAction.MoveCounter(side, counter, prefix)) as? ActionResult.Rejected)?.reason
        }
    }
}

/**
 * [stop] could not be added to the route: the engine's [reason], or null when no route from it reaches the
 * destination.
 */
data class RouteRefusal(
    val stop: HexCoord,
    val reason: Rejection?,
)

/** The nations that [result] brings into the war. */
internal fun newWarsOf(result: ActionResult.Applied) =
    result.events.filterIsInstance<DiplomacyEvent.NationEnteredWar>().map { it.nation }

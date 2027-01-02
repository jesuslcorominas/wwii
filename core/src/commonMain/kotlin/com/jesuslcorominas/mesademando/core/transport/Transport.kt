package com.jesuslcorominas.mesademando.core.transport

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexDirections
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.movement.Belligerence
import com.jesuslcorominas.mesademando.core.movement.DiplomaticBelligerence
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.movement.MovementBoard
import com.jesuslcorominas.mesademando.core.movement.MovementEvent
import com.jesuslcorominas.mesademando.core.movement.Mover
import com.jesuslcorominas.mesademando.core.movement.Reach
import com.jesuslcorominas.mesademando.core.movement.ReachSearch
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.EmbarkCost
import com.jesuslcorominas.mesademando.core.ruleset.TransportRules

/** A counter taken out of the game with what it carried: the new [state] and what happened. */
data class Elimination(
    val state: GameState,
    val events: List<GameEvent>,
)

/**
 * The transport rules: land counters go aboard naval and air counters ([embark]), travel with them while
 * they move ([resolveMove]) and get off next to them ([disembark]). Pure functions over a [GameContext]
 * and a [GameState]; the values come from `context.ruleset.config.transport` (capacity, what boarding and
 * landing cost, the strait bridge). The walk to the carrier and the bridge use the movement rules
 * ([Movement]), so there is a single set of step rules.
 *
 * A counter aboard is not on the board: it does not move, fight, exert a zone of control or enter a
 * territory until it gets off. The queries ([boardingOptions], [landingOptions]) do not look at the
 * phase, like the movement ones.
 */
object Transport {
    /**
     * Applies [action] in [movementPhase]: the land counter walks its path (if any) and goes aboard. It
     * counts as moved, and what it spent stays in [TransportLog.spent] to know whether it can still land
     * this turn.
     */
    fun embark(
        context: GameContext,
        state: GameState,
        action: GameAction.Embark,
        movementPhase: PhaseId,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): ActionResult {
        if (state.phase != movementPhase) return reject(TransportRejection.NotMovementPhase(state.phase.value))
        // The engine checks it before calling; repeated here because this function is public.
        action.path.firstOrNull { it !in context.map }?.let { return reject(EngineRejection.HexNotOnMap(it)) }
        val board = MovementBoard(context, state, belligerence)
        val boarding =
            when (val checked = boarding(board, action.counter, action.carrier, action.path)) {
                is Checked.No -> return ActionResult.Rejected(checked.reason)
                is Checked.Ok -> checked.value
            }
        val mover = boarding.mover
        val aboard = CounterLocation.Aboard(action.carrier)
        val walked =
            if (action.path.isEmpty()) {
                val log = state.movement
                ActionResult.Applied(
                    state.withCounter(mover.id, aboard).copy(
                        movement =
                            log.copy(
                                moved =
                                    log.moved + mover.id,
                            ),
                    ),
                )
            } else {
                Movement.travel(context, board, mover, action.path, boarding.pathCost, aboard, belligerence)
            }
        if (walked !is ActionResult.Applied) return walked
        val transport = walked.state.transport
        val events =
            walked.events.filterNot { it is MovementEvent.CounterMoved } +
                TransportEvent.Embarked(
                    mover.id,
                    action.carrier,
                    board.graph.coords[mover.start],
                    action.path,
                    boarding.spent,
                )
        return ActionResult.Applied(
            walked.state.copy(transport = transport.copy(spent = transport.spent + (mover.id to boarding.spent))),
            events,
        )
    }

    /**
     * Applies [action] in [movementPhase]: the counter gets off its carrier onto the hex, counts as moved,
     * and so does the carrier, which cannot go on after dropping cargo. Landing in an enemy zone of control
     * forces a combat, and the territory of the hex is entered through [belligerence].
     */
    fun disembark(
        context: GameContext,
        state: GameState,
        action: GameAction.Disembark,
        movementPhase: PhaseId,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): ActionResult {
        if (state.phase != movementPhase) return reject(TransportRejection.NotMovementPhase(state.phase.value))
        // The engine checks it before calling; repeated here because this function is public.
        if (action.hex !in context.map) return reject(EngineRejection.HexNotOnMap(action.hex))
        val board = MovementBoard(context, state, belligerence)
        val mover =
            when (val checked = landing(board, action.counter, action.hex)) {
                is Checked.No -> return ActionResult.Rejected(checked.reason)
                is Checked.Ok -> checked.value
            }
        val carrier = (state.locationOf(action.counter) as CounterLocation.Aboard).carrier
        val graph = board.graph
        val at = graph.indexOf(action.hex)
        val engaged =
            if (board.stopsIn(mover, at)) {
                board.enemySurfaceAround(mover.nation, at).map { graph.coords[it] }.sorted()
            } else {
                emptyList()
            }
        val log = state.movement
        val landed =
            state
                .withCounter(mover.id, CounterLocation.OnMap(action.hex))
                .copy(
                    movement =
                        log.copy(
                            moved = log.moved + mover.id + carrier,
                            mustAttack =
                                if (engaged.isEmpty()) {
                                    log.mustAttack
                                } else {
                                    log.mustAttack +
                                        (mover.id to engaged)
                                },
                        ),
                )
        val events = mutableListOf<GameEvent>(TransportEvent.Disembarked(mover.id, carrier, action.hex))
        if (engaged.isNotEmpty()) events += MovementEvent.ZoneOfControlEntered(mover.id, action.hex, engaged)
        return when (val entered = belligerence.enter(context, landed, mover.nation, action.hex)) {
            is ActionResult.Rejected -> entered
            is ActionResult.Applied -> ActionResult.Applied(entered.state, events + entered.events)
        }
    }

    /**
     * Applies a `MoveCounter`: the movement rules ([Movement.resolve]), and, for an air counter with
     * cargo, the path has to end at an airport its side controls. Cargo travels with its carrier.
     */
    fun resolveMove(
        context: GameContext,
        state: GameState,
        action: GameAction.MoveCounter,
        movementPhase: PhaseId,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): ActionResult {
        val end = action.path.lastOrNull()
        val loadedAircraft =
            context.counter(action.counter)?.type == CounterType.AIR &&
                state.countersAboard(action.counter).isNotEmpty()
        // A hex off the board is rejected by the movement rules.
        if (end != null &&
            end in context.map &&
            loadedAircraft &&
            state.phase == movementPhase &&
            !Airfields.isControlledBy(context, state, end, action.side)
        ) {
            return reject(TransportRejection.NotAtControlledAirport(action.counter, end))
        }
        return Movement.resolve(context, state, action, movementPhase, belligerence)
    }

    /**
     * Where [counter] can end a `MoveCounter` this turn: the reach of the movement rules
     * ([Movement.reachable]) and, for an air counter with cargo, only the airports its side controls,
     * the one rule of a move that [resolveMove] adds. Every path of the result is accepted by
     * `MoveCounter`, and no hex outside it is. Null if the counter cannot move, as for [Movement.reachable].
     */
    fun reachable(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): Reach? {
        val reach = Movement.reachable(context, state, counter, belligerence) ?: return null
        return onlyAirfieldsIfLoaded(context, state, counter, reach)
    }

    /**
     * [Movement.reachableVia] with the same filter as [reachable]: an aircraft carrying cargo can only end
     * on an airfield of its side. The hexes it can go through ([Reach.waypoints]) are not filtered.
     */
    fun reachableVia(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        via: List<HexCoord>,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): Reach? {
        val reach = Movement.reachableVia(context, state, counter, via, belligerence) ?: return null
        return onlyAirfieldsIfLoaded(context, state, counter, reach)
    }

    private fun onlyAirfieldsIfLoaded(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        reach: Reach,
    ): Reach {
        val loadedAircraft =
            context.counter(counter)?.type == CounterType.AIR && state.countersAboard(counter).isNotEmpty()
        if (!loadedAircraft) return reach
        val side = state.sideOfOrNull(context.counter(counter)?.nation ?: return reach) ?: return reach
        return reach.onlyAt { Airfields.isControlledBy(context, state, it, side) }
    }

    /**
     * Eliminates [counter] and every counter aboard it: if a carrier falls, its cargo falls with it. The
     * combat rules call it for every counter they eliminate; for a counter without cargo it only marks it
     * eliminated. Emits [TransportEvent.CargoLost] when there was cargo.
     */
    fun eliminateWithCargo(
        state: GameState,
        counter: CounterId,
    ): Elimination {
        val cargo = state.countersAboard(counter)
        val eliminated =
            (listOf(counter) + cargo).fold(state) { current, id -> current.withCounter(id, CounterLocation.Eliminated) }
        val events = if (cargo.isEmpty()) emptyList() else listOf(TransportEvent.CargoLost(counter, cargo))
        return Elimination(eliminated, events)
    }

    /**
     * The carriers [counter] can go aboard this turn, by carrier id, each with the cheapest path by land
     * to it (empty when it is already next to it). Empty if [counter] cannot go aboard anything. Every
     * option is accepted by `Embark`, and no other carrier is.
     */
    fun boardingOptions(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): Map<CounterId, List<HexCoord>> {
        val board = MovementBoard(context, state, belligerence)
        if (cargoIssue(board, counter) != null) return emptyMap()
        val mover = board.mover(counter) ?: return emptyMap()
        val rules = context.ruleset.config.transport
        val boardingCost = (rules.embarkCost as? EmbarkCost.Points)?.boarding
        val reach = if (boardingCost == null) null else ReachSearch(board).run(mover)
        val start = board.graph.coords[mover.start]
        val result = LinkedHashMap<CounterId, List<HexCoord>>()
        for ((carrier, location) in state.counters.entries.sortedBy { it.key.value }) {
            if (location !is CounterLocation.OnMap ||
                state.sideOfOrNull(context.counter(carrier)?.nation ?: continue) != mover.side
            ) {
                continue
            }
            if (carrierIssue(board, carrier, mover.side) != null) continue
            if (adjacent(start, location.hex)) {
                if (boardingCost == null || boardingCost <= mover.allowance) result[carrier] = emptyList()
                continue
            }
            if (reach == null || boardingCost == null) continue
            val best =
                reach.destinations
                    .filter { (hex, reached) ->
                        adjacent(hex, location.hex) &&
                            !reached.entersEnemyZone &&
                            reached.cost + boardingCost <= mover.allowance
                    }.minWithOrNull(compareBy({ it.value.cost }, { it.key }))
                    ?: continue
            result[carrier] = reach.pathTo(best.key) ?: continue
        }
        return result
    }

    /** Hexes the counter aboard can get off onto now, sorted. Every one is accepted by `Disembark`, and no other. */
    fun landingOptions(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): List<HexCoord> {
        val carrier = (state.locationOf(counter) as? CounterLocation.Aboard)?.carrier ?: return emptyList()
        val carrierHex = (state.locationOf(carrier) as? CounterLocation.OnMap)?.hex ?: return emptyList()
        val board = MovementBoard(context, state, belligerence)
        return carrierHex
            .neighbors()
            .filter { it in context.map && landing(board, counter, it) is Checked.Ok }
            .sorted()
    }

    /** How many land counters a counter of [type] can carry: none for a land counter. */
    fun capacityOf(
        rules: TransportRules,
        type: CounterType,
    ): Int =
        when (type) {
            CounterType.LAND -> 0
            CounterType.NAVAL -> rules.navalCapacity
            CounterType.AIR -> rules.airCapacity
        }

    private class Boarding(
        val mover: Mover,
        val pathCost: Int,
        val spent: Int,
    )

    private sealed interface Checked<out T> {
        data class Ok<T>(
            val value: T,
        ) : Checked<T>

        data class No(
            val reason: Rejection,
        ) : Checked<Nothing>
    }

    /** Whether [counter] can go aboard [carrier] after walking [path], and what it spends. */
    private fun boarding(
        board: MovementBoard,
        counter: CounterId,
        carrier: CounterId,
        path: List<HexCoord>,
    ): Checked<Boarding> {
        cargoIssue(board, counter)?.let { return Checked.No(it) }
        val mover = board.mover(counter) ?: return Checked.No(TransportRejection.NotOnMap(counter))
        carrierIssue(board, carrier, mover.side)?.let { return Checked.No(it) }
        val carrierHex = (board.state.locationOf(carrier) as CounterLocation.OnMap).hex
        val embarkCost = board.context.ruleset.config.transport.embarkCost
        var pathCost = 0
        var from = board.graph.coords[mover.start]
        if (path.isNotEmpty()) {
            if (embarkCost is EmbarkCost.WholeMovement) return Checked.No(TransportRejection.MustStartNextToCarrier)
            when (val walk = Movement.walk(board, mover, path)) {
                is Movement.Walk.Illegal -> return Checked.No(walk.reason)
                is Movement.Walk.Legal -> pathCost = walk.cost
            }
            from = path.last()
            if (board.stopsIn(mover, board.graph.indexOf(from))) {
                return Checked.No(TransportRejection.StoppedByZoneOfControl(from))
            }
        }
        if (!adjacent(from, carrierHex)) return Checked.No(TransportRejection.NotNextToCarrier(carrier, from))
        val spent =
            when (embarkCost) {
                is EmbarkCost.Points -> pathCost + embarkCost.boarding
                EmbarkCost.WholeMovement -> mover.allowance
            }
        if (spent > mover.allowance) return Checked.No(TransportRejection.NotEnoughMovement(spent, mover.allowance))
        return Checked.Ok(Boarding(mover, pathCost, spent))
    }

    /** Whether [counter], aboard a carrier, can get off onto [hex] now; the counter ready to land if so. */
    private fun landing(
        board: MovementBoard,
        counter: CounterId,
        hex: HexCoord,
    ): Checked<Mover> {
        val state = board.state
        val carrier =
            (state.locationOf(counter) as? CounterLocation.Aboard)?.carrier
                ?: return Checked.No(TransportRejection.NotAboard(counter))
        val carrierHex =
            (state.locationOf(carrier) as? CounterLocation.OnMap)?.hex
                ?: return Checked.No(TransportRejection.NotOnMap(carrier))
        if (!adjacent(carrierHex, hex)) return Checked.No(TransportRejection.NotNextToCarrier(carrier, hex))
        val mover = board.moverAt(counter, carrierHex) ?: return Checked.No(TransportRejection.NotAboard(counter))
        if (board.context.counter(carrier)?.type == CounterType.AIR &&
            !Airfields.isControlledBy(board.context, state, carrierHex, mover.side)
        ) {
            return Checked.No(TransportRejection.NotAtControlledAirport(carrier, carrierHex))
        }
        val at = board.graph.indexOf(hex)
        if (board.graph.terrainOf(at) != Terrain.LAND || board.endIssue(mover, at) != null) {
            return Checked.No(TransportRejection.CannotLand(hex))
        }
        val embarkCost = board.context.ruleset.config.transport.embarkCost
        if (embarkCost is EmbarkCost.Points) {
            val cost = state.transport.spentBy(counter) + embarkCost.landing
            if (cost > mover.allowance) return Checked.No(TransportRejection.NotEnoughMovement(cost, mover.allowance))
        }
        return Checked.Ok(mover)
    }

    /** Why [counter] cannot go aboard anything now: not a land counter, not on the board or already moved. */
    private fun cargoIssue(
        board: MovementBoard,
        counter: CounterId,
    ): Rejection? {
        val type = board.context.counter(counter)?.type ?: return TransportRejection.NotOnMap(counter)
        return when {
            type != CounterType.LAND -> TransportRejection.NotCargo(counter)
            board.state.locationOf(counter) !is CounterLocation.OnMap -> TransportRejection.NotOnMap(counter)
            board.state.movement.hasMoved(counter) -> TransportRejection.AlreadyMoved(counter)
            else -> null
        }
    }

    /** Why [carrier] cannot take one more counter of [side] now, or null if it can. */
    private fun carrierIssue(
        board: MovementBoard,
        carrier: CounterId,
        side: Side,
    ): Rejection? {
        val type = board.context.counter(carrier)?.type ?: return TransportRejection.NotCarrier(carrier)
        val capacity = capacityOf(board.context.ruleset.config.transport, type)
        val hex = (board.state.locationOf(carrier) as? CounterLocation.OnMap)?.hex
        return when {
            capacity == 0 -> TransportRejection.NotCarrier(carrier)
            hex == null -> TransportRejection.NotOnMap(carrier)
            board.state.countersAboard(carrier).size >= capacity -> TransportRejection.CarrierFull(carrier, capacity)
            type == CounterType.AIR && !Airfields.isControlledBy(board.context, board.state, hex, side) ->
                TransportRejection.NotAtControlledAirport(carrier, hex)
            else -> null
        }
    }

    private fun adjacent(
        a: HexCoord,
        b: HexCoord,
    ): Boolean = HexDirections.between(a, b) != null

    private fun reject(reason: Rejection) = ActionResult.Rejected(reason)
}

package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexDirections
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.transport.TransportEvent

/**
 * The movement rules: where a counter can go this turn and whether a move is legal. Pure functions over
 * a [GameContext] and a [GameState]; the values come from `context.ruleset.config` (movement factors,
 * river cost, mountains and passing over counters).
 *
 * The reach queries ([reachable], [reachableForSide]) do not look at the phase: the interface and the AI
 * can plan at any time. [resolve] applies a `MoveCounter` in the movement phase.
 */
object Movement {
    /** Where [counter] can end its move, or null if it cannot move (unknown, not on the board or already moved). */
    fun reachable(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): Reach? {
        if (state.movement.hasMoved(counter)) return null
        val board = MovementBoard(context, state, belligerence)
        val mover = board.mover(counter) ?: return null
        return ReachSearch(board).run(mover)
    }

    /**
     * Where [counter] can end its move along a route that starts with [via], and the hexes it can go
     * through after it ([Reach.waypoints]): every path of the result starts with [via], and the cheapest
     * continuation follows it. An empty [via] gives the destinations, costs and paths of [reachable].
     * Null if the counter cannot move, or if [via] is not the legal start of a move (the same step rules as
     * `MoveCounter`, within the allowance), so a route can be built stop by stop without repeating a rule.
     */
    fun reachableVia(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        via: List<HexCoord>,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): Reach? {
        if (state.movement.hasMoved(counter)) return null
        if (via.any { it !in context.map }) return null
        val board = MovementBoard(context, state, belligerence)
        val mover = board.mover(counter) ?: return null
        val walked = walkPrefix(board, mover, via, checkEnd = false) as? Prefix.Walked ?: return null
        if (walked.total(board) > mover.allowance) return null
        return ReachSearch(board).run(mover, ReachStart(walked.at, walked.spent, walked.penalty, walked.visited, via))
    }

    /**
     * Why [counter] cannot end its move in [hex] now, or null if it can: null exactly for the destinations
     * of [reachable] with the same [belligerence]. In order: it cannot move ([MovementRejection.AlreadyMoved],
     * [MovementRejection.NotOnMap]); [hex] itself does not take it ([MovementRejection.WrongTerrain],
     * [MovementRejection.ForbiddenTerritory], [MovementRejection.DestinationOccupied]); the cheapest route
     * costs more than it has ([MovementRejection.TooFar]); or no route gets there at any cost
     * ([MovementRejection.Unreachable]). The same board and search as [reachable]: no rule is repeated.
     */
    fun explain(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        hex: HexCoord,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): MovementRejection? {
        if (state.movement.hasMoved(counter)) return MovementRejection.AlreadyMoved(counter)
        val board = MovementBoard(context, state, belligerence)
        val mover = board.mover(counter) ?: return MovementRejection.NotOnMap(counter)
        val index = board.graph.indexOf(hex)
        if (index == MapGraph.NONE || index == mover.start) return MovementRejection.Unreachable(hex)
        if (!board.fits(mover, index)) return MovementRejection.WrongTerrain(counter, hex)
        board.endIssue(mover, index)?.let { return stepIssue(it, mover, hex) }
        val search = ReachSearch(board)
        if (hex in search.run(mover)) return null
        // No route visits a hex twice and no step costs more than the dearest step of the rules: a route
        // through every hex of the board fits in this allowance.
        val unbounded =
            search.run(
                board.withAllowance(
                    mover,
                    board.graph.size * board.maxStepCost + board.mountainPenalty,
                ),
            )
        val cheapest = unbounded.destinations[hex] ?: return MovementRejection.Unreachable(hex)
        return MovementRejection.TooFar(cheapest.cost, mover.allowance)
    }

    /**
     * Where every counter of [side] that can still move this turn can go, by counter id. The occupation of
     * the board and the zones of control are worked out once for all of them.
     */
    fun reachableForSide(
        context: GameContext,
        state: GameState,
        side: Side,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): Map<CounterId, Reach> {
        val board = MovementBoard(context, state, belligerence)
        val search = ReachSearch(board)
        val result = LinkedHashMap<CounterId, Reach>()
        for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
            if (location !is CounterLocation.OnMap || state.movement.hasMoved(id)) continue
            // Filtered before preparing the counter, so other sides' zones of control are never worked out.
            val nation = context.counter(id)?.nation ?: continue
            if (state.sideOfOrNull(nation) != side) continue
            val mover = board.mover(id) ?: continue
            result[id] = search.run(mover)
        }
        return result
    }

    /**
     * Applies [action] if it is a legal move in [movementPhase]: the counter goes to the last hex of the
     * path, is logged as moved, and if it stops in an enemy zone of control it must fight (logged in
     * [MovementLog.mustAttack]). Then each foreign land hex of the path is entered in order through
     * [belligerence], which may bring nations into the war.
     */
    fun resolve(
        context: GameContext,
        state: GameState,
        action: GameAction.MoveCounter,
        movementPhase: PhaseId,
        belligerence: Belligerence = DiplomaticBelligerence,
    ): ActionResult {
        if (state.phase != movementPhase) return reject(MovementRejection.NotMovementPhase(state.phase.value))
        if (state.movement.hasMoved(action.counter)) return reject(MovementRejection.AlreadyMoved(action.counter))
        // The engine checks both before calling; repeated here because this function is public.
        if (action.path.isEmpty()) return ActionResult.Rejected(EngineRejection.EmptyPath)
        action.path.firstOrNull { it !in context.map }?.let {
            return ActionResult.Rejected(
                EngineRejection.HexNotOnMap(it),
            )
        }
        val board = MovementBoard(context, state, belligerence)
        val mover = board.mover(action.counter) ?: return reject(MovementRejection.NotOnMap(action.counter))
        val walk = walk(board, mover, action.path)
        if (walk is Walk.Illegal) return reject(walk.reason)
        walk as Walk.Legal
        return travel(
            context,
            board,
            mover,
            action.path,
            walk.cost,
            CounterLocation.OnMap(action.path.last()),
            belligerence,
        )
    }

    internal sealed interface Walk {
        data class Legal(
            val cost: Int,
        ) : Walk

        data class Illegal(
            val reason: MovementRejection,
        ) : Walk
    }

    /**
     * Follows [path] with the same step rules as the reach search: each hex is a neighbour of the one
     * before, or the opposite shore of a strait with a bridge open to the counter.
     */
    internal fun walk(
        board: MovementBoard,
        mover: Mover,
        path: List<HexCoord>,
    ): Walk {
        val walked =
            when (val prefix = walkPrefix(board, mover, path, checkEnd = true)) {
                is Prefix.Illegal -> return Walk.Illegal(prefix.reason)
                is Prefix.Walked -> prefix
            }
        val total = walked.total(board)
        if (total > mover.allowance) return Walk.Illegal(MovementRejection.TooFar(total, mover.allowance))
        return Walk.Legal(total)
    }

    internal sealed interface Prefix {
        /**
         * [path] followed up to [at] (a graph index), with [spent] points on its steps, whether it entered a
         * mountain with the one-off [penalty] and the hexes it [visited] (the start included).
         */
        class Walked(
            val at: Int,
            val spent: Int,
            val penalty: Boolean,
            val visited: Set<Int>,
        ) : Prefix {
            fun total(board: MovementBoard): Int = spent + if (penalty) board.mountainPenalty else 0
        }

        data class Illegal(
            val reason: MovementRejection,
        ) : Prefix
    }

    /**
     * The steps of [walk] without the allowance: its last hex is checked as a destination only if
     * [checkEnd], since the fixed start of a route ([reachableVia]) may end where no counter can stop.
     */
    private fun walkPrefix(
        board: MovementBoard,
        mover: Mover,
        path: List<HexCoord>,
        checkEnd: Boolean,
    ): Prefix {
        val graph = board.graph
        val visited = hashSetOf(mover.start)
        var at = mover.start
        var spent = 0
        var penalty = false
        for ((step, hex) in path.withIndex()) {
            val next = graph.indexOf(hex)
            val direction = HexDirections.between(graph.coords[at], hex)
            val strait = if (direction == null) board.openStrait(mover, at, next) else MapGraph.NONE
            if (direction == null && strait == MapGraph.NONE) {
                return Prefix.Illegal(MovementRejection.NotAdjacent(graph.coords[at], hex))
            }
            if (!visited.add(next)) return Prefix.Illegal(MovementRejection.RepeatedHex(hex))
            if (at != mover.start && board.stopsIn(mover, at)) {
                return Prefix.Illegal(MovementRejection.StoppedByZoneOfControl(graph.coords[at]))
            }
            // The last hex is checked as a destination first: an occupied one is reported as such.
            val isLast = step == path.lastIndex
            if (checkEnd && isLast) {
                board.endIssue(mover, next)?.let { return Prefix.Illegal(stepIssue(it, mover, hex)) }
            }
            val cost = direction?.let { board.stepCost(mover, at, it, next) } ?: board.bridgeCost(mover, strait, next)
            if (cost < 0) return Prefix.Illegal(stepIssue(cost, mover, hex))
            spent += cost
            penalty = penalty || board.entersPenaltyMountain(mover, next)
            at = next
        }
        return Prefix.Walked(at, spent, penalty, visited)
    }

    /**
     * Takes [mover] along the legal [path] (costing [cost]) to [arrival]: logs it as moved, counts the
     * strait bridges it crossed, and, if it stays on the board in an enemy zone of control, logs the
     * combat it must fight. Then each foreign land hex of the path is entered in order through
     * [belligerence]. Shared by `MoveCounter` and by a land counter that walks to its carrier.
     */
    internal fun travel(
        context: GameContext,
        board: MovementBoard,
        mover: Mover,
        path: List<HexCoord>,
        cost: Int,
        arrival: CounterLocation,
        belligerence: Belligerence,
    ): ActionResult {
        val graph = board.graph
        val end = graph.indexOf(path.last())
        val engaged =
            if (arrival is CounterLocation.OnMap && board.stopsIn(mover, end)) {
                board.enemySurfaceAround(mover.nation, end).map { graph.coords[it] }.sorted()
            } else {
                emptyList()
            }
        val crossings = crossings(board, mover, path)
        val log = board.state.movement
        val transport = board.state.transport
        var state =
            board.state
                .withCounter(mover.id, arrival)
                .copy(
                    movement =
                        log.copy(
                            moved = log.moved + mover.id,
                            mustAttack =
                                if (engaged.isEmpty()) {
                                    log.mustAttack
                                } else {
                                    log.mustAttack +
                                        (mover.id to engaged)
                                },
                        ),
                    transport =
                        transport.copy(
                            bridgeCrossings =
                                crossings.fold(transport.bridgeCrossings) { counts, crossed ->
                                    counts + (crossed.ship to (counts[crossed.ship] ?: 0) + 1)
                                },
                        ),
                )
        val events =
            mutableListOf<GameEvent>(MovementEvent.CounterMoved(mover.id, graph.coords[mover.start], path, cost))
        events += crossings
        if (engaged.isNotEmpty()) events += MovementEvent.ZoneOfControlEntered(mover.id, path.last(), engaged)
        path.forEachIndexed { index, hex ->
            if (context.map.hex(hex)?.terrain != Terrain.LAND) return@forEachIndexed
            if (!countsAsEntry(mover.type, isDestination = index == path.lastIndex)) return@forEachIndexed
            when (val entered = belligerence.enter(context, state, mover.nation, hex)) {
                is ActionResult.Rejected -> return entered
                is ActionResult.Applied -> {
                    state = entered.state
                    events += entered.events
                }
            }
        }
        return ActionResult.Applied(state, events)
    }

    /** The strait bridges [path] crosses (consecutive hexes that are not neighbours), in order. */
    private fun crossings(
        board: MovementBoard,
        mover: Mover,
        path: List<HexCoord>,
    ): List<TransportEvent.StraitCrossed> {
        val graph = board.graph
        val result = ArrayList<TransportEvent.StraitCrossed>()
        var from = graph.coords[mover.start]
        for (to in path) {
            if (HexDirections.between(from, to) == null) {
                val strait = board.openStrait(mover, graph.indexOf(from), graph.indexOf(to))
                val ship = checkNotNull(board.bridgeShip(mover.side, strait)) { "Walked over a closed bridge" }
                result += TransportEvent.StraitCrossed(mover.id, ship, graph.coords[strait], from, to)
            }
            from = to
        }
        return result
    }

    private fun stepIssue(
        code: Int,
        mover: Mover,
        hex: HexCoord,
    ): MovementRejection =
        when (code) {
            MovementBoard.WRONG_TERRAIN -> MovementRejection.WrongTerrain(mover.id, hex)
            MovementBoard.FORBIDDEN -> MovementRejection.ForbiddenTerritory(hex)
            MovementBoard.OCCUPIED -> MovementRejection.DestinationOccupied(hex)
            else -> MovementRejection.Blocked(hex)
        }

    private fun reject(reason: MovementRejection) = ActionResult.Rejected(reason)
}

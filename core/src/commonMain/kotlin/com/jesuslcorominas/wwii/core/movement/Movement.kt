package com.jesuslcorominas.wwii.core.movement

import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.EngineRejection
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEvent
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.PhaseId
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.map.HexDirections
import com.jesuslcorominas.wwii.core.map.Terrain
import com.jesuslcorominas.wwii.core.nation.Side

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
        return applyMove(context, board, mover, action.path, walk, belligerence)
    }

    private sealed interface Walk {
        data class Legal(
            val cost: Int,
        ) : Walk

        data class Illegal(
            val reason: MovementRejection,
        ) : Walk
    }

    /** Follows [path] with the same step rules as the reach search. */
    private fun walk(
        board: MovementBoard,
        mover: Mover,
        path: List<HexCoord>,
    ): Walk {
        val graph = board.graph
        val visited = hashSetOf(mover.start)
        var at = mover.start
        var spent = 0
        var penalty = false
        for ((step, hex) in path.withIndex()) {
            val next = graph.indexOf(hex)
            val direction =
                HexDirections.between(graph.coords[at], hex)
                    ?: return Walk.Illegal(MovementRejection.NotAdjacent(graph.coords[at], hex))
            if (!visited.add(next)) return Walk.Illegal(MovementRejection.RepeatedHex(hex))
            if (at != mover.start && board.stopsIn(mover, at)) {
                return Walk.Illegal(MovementRejection.StoppedByZoneOfControl(graph.coords[at]))
            }
            // The last hex is checked as a destination first: an occupied one is reported as such.
            val isLast = step == path.lastIndex
            if (isLast) board.endIssue(mover, next)?.let { return Walk.Illegal(stepIssue(it, mover, hex)) }
            val cost = board.stepCost(mover, at, direction, next)
            if (cost < 0) return Walk.Illegal(stepIssue(cost, mover, hex))
            spent += cost
            penalty = penalty || board.entersPenaltyMountain(mover, next)
            at = next
        }
        val total = spent + if (penalty) board.mountainPenalty else 0
        if (total > mover.allowance) return Walk.Illegal(MovementRejection.TooFar(total, mover.allowance))
        return Walk.Legal(total)
    }

    private fun applyMove(
        context: GameContext,
        board: MovementBoard,
        mover: Mover,
        path: List<HexCoord>,
        walk: Walk.Legal,
        belligerence: Belligerence,
    ): ActionResult {
        val graph = board.graph
        val end = graph.indexOf(path.last())
        val engaged =
            if (board.stopsIn(mover, end)) {
                board
                    .enemySurfaceAround(mover.nation, end)
                    .map {
                        graph.coords[it]
                    }.sorted()
            } else {
                emptyList()
            }
        val log = board.state.movement
        var state =
            board.state
                .withCounter(mover.id, CounterLocation.OnMap(path.last()))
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
                )
        val events =
            mutableListOf<GameEvent>(MovementEvent.CounterMoved(mover.id, graph.coords[mover.start], path, walk.cost))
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

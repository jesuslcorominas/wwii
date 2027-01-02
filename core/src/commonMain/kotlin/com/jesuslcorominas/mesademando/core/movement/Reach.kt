package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.map.HexCoord

/**
 * A hex where a counter can end its move: the cheapest [cost] to get there and whether it stops in an enemy
 * zone of control.
 */
data class ReachableHex(
    val cost: Int,
    val entersEnemyZone: Boolean,
)

/**
 * Where [counter] can end its move from [from] this turn, and the cheapest path to each hex. Every path
 * of [pathTo] is accepted by `MoveCounter`, and no hex outside [destinations] is.
 *
 * A reach that continues a route already fixed ([via], from `Movement.reachableVia`) also lists the
 * hexes the counter can go through and keep moving ([waypoints]); every path of [pathTo] then starts with
 * [via].
 */
class Reach internal constructor(
    val counter: CounterId,
    val from: HexCoord,
    /** Movement points the counter has this turn. */
    val allowance: Int,
    val destinations: Map<HexCoord, ReachableHex>,
    private val coords: List<HexCoord>,
    private val endState: Map<HexCoord, Int>,
    private val previous: Map<Int, Int>,
    /** The fixed start of every path, without [from]: empty for a plain reach. */
    val via: List<HexCoord> = emptyList(),
    private val throughState: Map<HexCoord, Int> = emptyMap(),
) {
    /**
     * Hexes the counter can go through after [via] and still keep moving (not an enemy zone of control),
     * whether or not it could end there: the stops a route can be built with. Empty for a plain reach.
     */
    val waypoints: Set<HexCoord> get() = throughState.keys

    operator fun contains(hex: HexCoord): Boolean = hex in destinations

    /** This reach with only the destinations that pass [keep]; the paths and the waypoints do not change. */
    internal fun onlyAt(keep: (HexCoord) -> Boolean): Reach =
        Reach(
            counter = counter,
            from = from,
            allowance = allowance,
            destinations = destinations.filterKeys(keep),
            coords = coords,
            endState = endState.filterKeys(keep),
            previous = previous,
            via = via,
            throughState = throughState,
        )

    /**
     * The cheapest path from [from] to [hex] (starting with [via]), without [from], or null if the counter
     * cannot end there nor go through it.
     */
    fun pathTo(hex: HexCoord): List<HexCoord>? {
        var state = endState[hex] ?: throughState[hex] ?: return null
        val path = ArrayList<HexCoord>()
        while (true) {
            val before = previous[state] ?: break
            path += coords[state / 2]
            state = before
        }
        path.reverse()
        return if (via.isEmpty()) path else via + path
    }
}

/**
 * Where a search starts when it continues a fixed route: the hex [at] the route reaches, the points
 * already [spent] on it (mountain penalty aside), whether it already used the one-off mountain [penalty],
 * the hexes it already visited ([visited], never entered again) and the route itself ([via]).
 */
internal class ReachStart(
    val at: Int,
    val spent: Int,
    val penalty: Boolean,
    val visited: Set<Int>,
    val via: List<HexCoord>,
)

/**
 * Cheapest-path search over (hex, mountain penalty used) with a bucket queue: costs are small integers,
 * so states come out in cost order without a heap. Buffers are reused between counters of one query.
 * Besides the six neighbours, a land counter follows the strait bridges of the board (shore to shore).
 */
internal class ReachSearch(
    private val board: MovementBoard,
) {
    private val graph = board.graph
    private val cost = IntArray(graph.size * 2)
    private val before = IntArray(graph.size * 2)
    private val bridges = board.hasBridges

    /** The reach of [mover]: from its own hex, or continuing the route of [start] if given. */
    fun run(
        mover: Mover,
        start: ReachStart? = null,
    ): Reach {
        cost.fill(UNREACHED)
        val buckets = List(mover.allowance + 1) { IntList() }
        val touched = IntList()
        val origin = (start?.at ?: mover.start) * 2 + if (start?.penalty == true) 1 else 0
        val spentBefore = start?.spent ?: 0
        cost[origin] = spentBefore
        before[origin] = NO_STATE
        buckets[spentBefore].add(origin)
        touched.add(origin)
        for (spent in 0..mover.allowance) {
            val bucket = buckets[spent]
            var i = 0
            while (i < bucket.size) {
                val state = bucket[i++]
                if (cost[state] != spent) continue
                val at = state / 2
                if (at != mover.start && board.stopsIn(mover, at)) continue
                for (direction in 0 until MapGraph.DIRECTIONS) {
                    val next = graph.neighbor(at, direction)
                    if (next == MapGraph.NONE) continue
                    if (start != null && next in start.visited) continue
                    relax(mover, state, spent, next, board.stepCost(mover, at, direction, next), buckets, touched)
                }
                if (bridges) {
                    val links = graph.bridgesFrom(at)
                    for (link in links.indices step 2) {
                        val next = links[link + 1]
                        if (start != null && next in start.visited) continue
                        relax(mover, state, spent, next, board.bridgeCost(mover, links[link], next), buckets, touched)
                    }
                }
            }
        }
        return collect(mover, touched, start)
    }

    /** Reaches [next] from [state] if [step] is a legal cost and the result is cheaper than what is known. */
    private fun relax(
        mover: Mover,
        state: Int,
        spent: Int,
        next: Int,
        step: Int,
        buckets: List<IntList>,
        touched: IntList,
    ) {
        if (step < 0) return
        val penalty = if (state % 2 == 1 || board.entersPenaltyMountain(mover, next)) 1 else 0
        val total = spent + step
        if (total > mover.allowance - penalty * board.mountainPenalty) return
        val nextState = next * 2 + penalty
        if (total >= cost[nextState]) return
        if (cost[nextState] == UNREACHED) touched.add(nextState)
        cost[nextState] = total
        before[nextState] = state
        buckets[total].add(nextState)
    }

    private fun collect(
        mover: Mover,
        touched: IntList,
        start: ReachStart?,
    ): Reach {
        val origin = start?.at ?: mover.start
        val best = HashMap<Int, Int>()
        val bestCost = HashMap<Int, Int>()
        val through = HashMap<Int, Int>()
        val throughCost = HashMap<Int, Int>()
        val previous = HashMap<Int, Int>()
        for (i in 0 until touched.size) {
            val state = touched[i]
            if (before[state] != NO_STATE) previous[state] = before[state]
            val at = state / 2
            val total = cost[state] + (state % 2) * board.mountainPenalty
            if (start != null &&
                at != origin &&
                !board.stopsIn(mover, at)
            ) {
                keepCheapest(through, throughCost, at, state, total)
            }
            // The starting hex is no destination, nor a hex where the counter may not end its move.
            if (at == mover.start || board.endIssue(mover, at) != null) continue
            // Any other hex is, [origin] included: the last hex of a fixed route is the route as it is.
            keepCheapest(best, bestCost, at, state, total)
        }
        val destinations = LinkedHashMap<HexCoord, ReachableHex>()
        val endState = HashMap<HexCoord, Int>()
        for (at in best.keys.sortedBy { graph.coords[it] }) {
            val coord = graph.coords[at]
            destinations[coord] = ReachableHex(bestCost.getValue(at), board.stopsIn(mover, at))
            endState[coord] = best.getValue(at)
        }
        return Reach(
            counter = mover.id,
            from = graph.coords[mover.start],
            allowance = mover.allowance,
            destinations = destinations,
            coords = graph.coords,
            endState = endState,
            previous = previous,
            via = start?.via.orEmpty(),
            throughState = through.entries.associate { (at, state) -> graph.coords[at] to state },
        )
    }

    /** Keeps in [best] the cheapest state of [at] (the lowest state on a tie, so the result is stable). */
    private fun keepCheapest(
        best: HashMap<Int, Int>,
        bestCost: HashMap<Int, Int>,
        at: Int,
        state: Int,
        total: Int,
    ) {
        val known = bestCost[at]
        if (known == null || total < known || (total == known && state < best.getValue(at))) {
            best[at] = state
            bestCost[at] = total
        }
    }

    private companion object {
        const val UNREACHED = Int.MAX_VALUE
        const val NO_STATE = -1
    }
}

/** A growable list of ints without boxing. */
internal class IntList {
    private var items = IntArray(INITIAL_CAPACITY)
    var size = 0
        private set

    fun add(value: Int) {
        if (size == items.size) items = items.copyOf(size * 2)
        items[size++] = value
    }

    operator fun get(index: Int): Int = items[index]

    private companion object {
        const val INITIAL_CAPACITY = 16
    }
}

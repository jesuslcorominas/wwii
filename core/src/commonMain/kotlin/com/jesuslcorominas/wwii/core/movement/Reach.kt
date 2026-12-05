package com.jesuslcorominas.wwii.core.movement

import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.map.HexCoord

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
) {
    operator fun contains(hex: HexCoord): Boolean = hex in destinations

    /** This reach with only the destinations that pass [keep]; the paths to them do not change. */
    internal fun onlyAt(keep: (HexCoord) -> Boolean): Reach =
        Reach(
            counter = counter,
            from = from,
            allowance = allowance,
            destinations = destinations.filterKeys(keep),
            coords = coords,
            endState = endState.filterKeys(keep),
            previous = previous,
        )

    /** The cheapest path from [from] to [hex], without [from], or null if the counter cannot end there. */
    fun pathTo(hex: HexCoord): List<HexCoord>? {
        var state = endState[hex] ?: return null
        val path = ArrayList<HexCoord>()
        while (true) {
            val before = previous[state] ?: break
            path += coords[state / 2]
            state = before
        }
        path.reverse()
        return path
    }
}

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

    fun run(mover: Mover): Reach {
        cost.fill(UNREACHED)
        val buckets = List(mover.allowance + 1) { IntList() }
        val touched = IntList()
        val origin = mover.start * 2
        cost[origin] = 0
        before[origin] = NO_STATE
        buckets[0].add(origin)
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
                    relax(mover, state, spent, next, board.stepCost(mover, at, direction, next), buckets, touched)
                }
                if (bridges) {
                    val links = graph.bridgesFrom(at)
                    for (link in links.indices step 2) {
                        val next = links[link + 1]
                        relax(mover, state, spent, next, board.bridgeCost(mover, links[link], next), buckets, touched)
                    }
                }
            }
        }
        return collect(mover, touched)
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
    ): Reach {
        val best = HashMap<Int, Int>()
        val bestCost = HashMap<Int, Int>()
        val previous = HashMap<Int, Int>()
        for (i in 0 until touched.size) {
            val state = touched[i]
            if (before[state] != NO_STATE) previous[state] = before[state]
            val at = state / 2
            if (at == mover.start || board.endIssue(mover, at) != null) continue
            val total = cost[state] + (state % 2) * board.mountainPenalty
            val known = bestCost[at]
            if (known == null || total < known || (total == known && state < best.getValue(at))) {
                best[at] = state
                bestCost[at] = total
            }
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
        )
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

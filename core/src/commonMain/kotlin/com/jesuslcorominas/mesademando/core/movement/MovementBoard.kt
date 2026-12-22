package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.MountainMovement
import com.jesuslcorominas.mesademando.core.ruleset.PassOverRule

/** A counter about to move, with what the search needs about it precomputed. */
internal class Mover(
    val id: CounterId,
    val nation: NationId,
    val side: Side,
    val type: CounterType,
    val start: Int,
    val allowance: Int,
    /** Hexes under an enemy zone of control, by graph index; null for aircraft, which ignore them. */
    val zone: BooleanArray?,
    /** Whether the counter may enter the territory of each nation of the graph, by nation index. */
    val entry: BooleanArray,
)

/**
 * One state of the board seen by the movement rules: where every counter is (by side, and whether it is
 * surface or air) and, lazily per nation, its enemies' zones of control and the territories it may
 * enter. Built once per query and shared by every counter it moves; the step rules here are the only
 * ones, used both by the reach search and by the validation of a move.
 */
internal class MovementBoard(
    val context: GameContext,
    val state: GameState,
    private val belligerence: Belligerence,
) {
    val graph: MapGraph = context.movementGraph
    private val rules = context.ruleset.config

    /** Bits `1 shl side.ordinal` for any counter, `1 shl (side.ordinal + SURFACE_SHIFT)` for surface ones. */
    private val occupancy = IntArray(graph.size)
    private val surfaceIndexes = ArrayList<Int>()
    private val surfaceNations = ArrayList<NationId>()
    private val zones = HashMap<NationId, BooleanArray>()

    /** The naval counter in each strait, by strait index, with its side. */
    private val straitShips = HashMap<Int, Pair<CounterId, Side>>()
    private val bridge = rules.transport.straitBridge
    private val entries = HashMap<NationId, BooleanArray>()

    val mountainPenalty: Int = (rules.mountain.movement as? MountainMovement.PenaltyWhenCrossed)?.points ?: 0
    private val mountainCost: Int = (rules.mountain.movement as? MountainMovement.CostPerHex)?.cost ?: 1
    private val passOverCost: Int =
        when (val rule = rules.passOver) {
            PassOverRule.Never -> BLOCKED
            is PassOverRule.OwnSurface -> rule.extraCost
        }

    /** The most one step can cost under these rules: the dearest hex, a river, passing over and a bridge. */
    val maxStepCost: Int =
        maxOf(mountainCost, 1) + rules.movement.riverCrossingCost + maxOf(passOverCost, 0) + (bridge?.cost ?: 0)

    init {
        for ((id, location) in state.counters) {
            if (location !is CounterLocation.OnMap) continue
            val index = graph.indexOf(location.hex)
            val counter = context.counter(id) ?: continue
            val side = state.sideOfOrNull(counter.nation) ?: continue
            if (index == MapGraph.NONE) continue
            occupancy[index] = occupancy[index] or (1 shl side.ordinal)
            // One counter per hex: a strait holds at most one naval counter, the one that can bridge it.
            if (counter.type == CounterType.NAVAL && graph.isStrait(index)) straitShips[index] = id to side
            if (counter.type != CounterType.AIR) {
                occupancy[index] = occupancy[index] or (1 shl (side.ordinal + SURFACE_SHIFT))
                surfaceIndexes += index
                surfaceNations += counter.nation
            }
        }
    }

    /** The counter [id] ready to move, or null if it is unknown or not on the board. */
    fun mover(id: CounterId): Mover? {
        val location = state.locationOf(id) as? CounterLocation.OnMap ?: return null
        return moverAt(id, location.hex)
    }

    /**
     * The counter [id] ready to move as if it stood on [hex], or null if it is unknown or [hex] is off
     * the board. For a counter aboard a carrier, [hex] is the carrier's.
     */
    fun moverAt(
        id: CounterId,
        hex: HexCoord,
    ): Mover? {
        val counter = context.counter(id) ?: return null
        val side = state.sideOfOrNull(counter.nation) ?: return null
        val start = graph.indexOf(hex)
        if (start == MapGraph.NONE) return null
        return Mover(
            id = id,
            nation = counter.nation,
            side = side,
            type = counter.type,
            start = start,
            allowance = rules.movement.factorOf(counter.type),
            zone = if (counter.type == CounterType.AIR) null else zoneAgainst(counter.nation),
            entry = entryFor(counter.nation),
        )
    }

    /**
     * Cost of the step of [mover] from [from] to its neighbour [to] in [direction], or a negative code
     * ([WRONG_TERRAIN], [FORBIDDEN], [BLOCKED]) if it cannot take it. Mountains with a one-off penalty
     * cost nothing here: see [entersPenaltyMountain].
     */
    fun stepCost(
        mover: Mover,
        from: Int,
        direction: Int,
        to: Int,
    ): Int {
        val cost = enterCost(mover, to)
        if (cost < 0) return cost
        val river = mover.type == CounterType.LAND && graph.hasRiver(from, direction)
        return if (river) cost + rules.movement.riverCrossingCost else cost
    }

    /**
     * Cost for the land counter [mover] to cross from one shore of [strait] to the opposite shore [to]
     * over the strait bridge: the step onto [to] plus the bridge cost. A negative code if it cannot: no
     * bridge in the rules, no naval counter of its side in the strait, or that one has let across all the
     * counters it can this turn.
     */
    fun bridgeCost(
        mover: Mover,
        strait: Int,
        to: Int,
    ): Int {
        val rule = bridge ?: return BLOCKED
        if (mover.type != CounterType.LAND || bridgeShip(mover.side, strait) == null) return BLOCKED
        val cost = enterCost(mover, to)
        return if (cost < 0) cost else cost + rule.cost
    }

    /**
     * A strait that joins the shores [from] and [to] with its bridge open to [mover] now, or
     * [MapGraph.NONE]: two shores of a strait are joined only while a bridge is open. If several straits
     * join the same shores, the first open one in the map's order, the one the reach search also follows.
     */
    fun openStrait(
        mover: Mover,
        from: Int,
        to: Int,
    ): Int {
        val links = graph.bridgesFrom(from)
        for (link in links.indices step 2) {
            if (links[link + 1] == to && bridgeShip(mover.side, links[link]) != null) return links[link]
        }
        return MapGraph.NONE
    }

    /** Whether some strait could carry land counters for anybody: the reach search skips bridges otherwise. */
    val hasBridges: Boolean get() = bridge != null && straitShips.isNotEmpty()

    /** The naval counter of [side] in [strait] that can still let a land counter across this turn, or null. */
    fun bridgeShip(
        side: Side,
        strait: Int,
    ): CounterId? {
        val limit = bridge?.countersPerTurn ?: return null
        val (ship, shipSide) = straitShips[strait] ?: return null
        if (shipSide != side || state.transport.crossingsOf(ship) >= limit) return null
        return ship
    }

    /** Whether [mover] can stand on the terrain of [index] on its way: land, sea, or any for aircraft. */
    fun fits(
        mover: Mover,
        index: Int,
    ): Boolean {
        val terrain = graph.terrainOf(index)
        return when (mover.type) {
            CounterType.LAND -> terrain == Terrain.LAND
            CounterType.NAVAL -> terrain == Terrain.SEA
            CounterType.AIR -> true
        }
    }

    /** What entering [to] costs [mover] before rivers, or a negative code if it cannot enter it. */
    private fun enterCost(
        mover: Mover,
        to: Int,
    ): Int {
        val terrain = graph.terrainOf(to)
        if (!fits(mover, to)) return WRONG_TERRAIN
        if (terrain == Terrain.LAND && countsAsEntry(mover.type, isDestination = false) && !mayEnter(mover, to)) {
            return FORBIDDEN
        }
        var cost = 1
        if (mover.type == CounterType.LAND && graph.isMountain(to)) cost = mountainCost
        val occupied = occupancy[to]
        if (occupied != 0 && mover.type != CounterType.AIR) {
            val others = occupied and SIDE_MASK and (1 shl mover.side.ordinal).inv()
            if (others != 0) return BLOCKED
            if (occupied and (1 shl (mover.side.ordinal + SURFACE_SHIFT)) != 0) {
                if (passOverCost < 0) return BLOCKED
                cost += passOverCost
            }
        }
        return cost
    }

    /** [mover] with [allowance] movement points instead of its own. */
    fun withAllowance(
        mover: Mover,
        allowance: Int,
    ): Mover = Mover(mover.id, mover.nation, mover.side, mover.type, mover.start, allowance, mover.zone, mover.entry)

    /** Whether stepping into [to] uses up the one-off mountain penalty of [mover]. */
    fun entersPenaltyMountain(
        mover: Mover,
        to: Int,
    ): Boolean = mountainPenalty > 0 && mover.type == CounterType.LAND && graph.isMountain(to)

    /** Whether [mover] has to stop in [index]: an enemy zone of control. */
    fun stopsIn(
        mover: Mover,
        index: Int,
    ): Boolean = mover.zone?.get(index) == true

    /** Why [mover] cannot end its move in [index] (one counter per hex, no lakes), or null if it can. */
    fun endIssue(
        mover: Mover,
        index: Int,
    ): Int? {
        val terrain = graph.terrainOf(index)
        return when {
            terrain == Terrain.LAKE -> WRONG_TERRAIN
            terrain == Terrain.LAND && countsAsEntry(mover.type, isDestination = true) && !mayEnter(mover, index) ->
                FORBIDDEN
            occupancy[index] != 0 -> OCCUPIED
            else -> null
        }
    }

    /** Hexes next to [index] with surface counters of nations at war with [nation], sorted. */
    fun enemySurfaceAround(
        nation: NationId,
        index: Int,
    ): List<Int> {
        val around = (0 until MapGraph.DIRECTIONS).map { graph.neighbor(index, it) }.filter { it != MapGraph.NONE }
        return surfaceIndexes.indices
            .filter { surfaceIndexes[it] in around && belligerence.areEnemies(state, nation, surfaceNations[it]) }
            .map { surfaceIndexes[it] }
            .distinct()
    }

    private fun mayEnter(
        mover: Mover,
        index: Int,
    ): Boolean = mover.entry[graph.nationIndexOf(index)]

    private fun zoneAgainst(nation: NationId): BooleanArray =
        zones.getOrPut(nation) {
            val zone = BooleanArray(graph.size)
            for (i in surfaceIndexes.indices) {
                if (!belligerence.areEnemies(state, nation, surfaceNations[i])) continue
                val at = surfaceIndexes[i]
                for (direction in 0 until MapGraph.DIRECTIONS) {
                    val neighbor = graph.neighbor(at, direction)
                    if (neighbor != MapGraph.NONE) zone[neighbor] = true
                }
            }
            zone
        }

    private fun entryFor(nation: NationId): BooleanArray =
        entries.getOrPut(nation) {
            BooleanArray(
                graph.nations.size,
            ) { belligerence.mayEnterTerritoryOf(context, state, nation, graph.nations[it]) }
        }

    companion object {
        const val WRONG_TERRAIN = -1
        const val FORBIDDEN = -2
        const val BLOCKED = -3
        const val OCCUPIED = -4

        /** One bit per side for any counter, then one per side for surface counters: both fit in an Int. */
        private val SURFACE_SHIFT = Side.entries.size
        private val SIDE_MASK = (1 shl SURFACE_SHIFT) - 1

        init {
            check(2 * SURFACE_SHIFT <= Int.SIZE_BITS - 1) { "Too many sides for the occupancy bits" }
        }
    }
}

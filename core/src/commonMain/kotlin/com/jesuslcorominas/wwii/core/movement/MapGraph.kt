package com.jesuslcorominas.wwii.core.movement

import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.map.HexDirections
import com.jesuslcorominas.wwii.core.map.HexMap
import com.jesuslcorominas.wwii.core.map.Terrain
import com.jesuslcorominas.wwii.core.nation.NationId

/**
 * The board as flat arrays for the movement search: every hex gets a dense index (0 until [size]) and
 * neighbours, terrain, mountains, rivers and territory owners are looked up by index, without maps or
 * allocation. Built once per [HexMap]; `GameContext.movementGraph` keeps it for the whole game.
 */
class MapGraph(
    map: HexMap,
) {
    /** Coordinates by index, in the map's declaration order. */
    val coords: List<HexCoord> = map.hexes.map { it.coord }

    val size: Int = coords.size

    private val indexByCoord: Map<HexCoord, Int> = coords.withIndex().associate { (index, coord) -> coord to index }

    /** Nations that own territory on the map; [nationIndexOf] points into this list. */
    val nations: List<NationId> = map.nations()

    private val neighbors = IntArray(size * DIRECTIONS) { NONE }
    private val river = BooleanArray(size * DIRECTIONS)
    private val terrain = arrayOfNulls<Terrain>(size)
    private val mountain = BooleanArray(size)
    private val strait = BooleanArray(size)
    private val nationIndex = IntArray(size) { NONE }

    /** For each strait shore, pairs (strait, opposite shore) of the straits it is on. */
    private val bridges: Map<Int, IntArray>

    init {
        val nationIndexById = nations.withIndex().associate { (index, nation) -> nation to index }
        map.hexes.forEachIndexed { index, hex ->
            terrain[index] = hex.terrain
            mountain[index] = hex.mountain
            strait[index] = hex.strait != null
            map.territoryAt(hex.coord)?.let { nationIndex[index] = nationIndexById.getValue(it.nation) }
            for (direction in 0 until DIRECTIONS) {
                val neighbor = hex.coord.neighbor(direction)
                val neighborIndex = indexByCoord[neighbor] ?: continue
                neighbors[index * DIRECTIONS + direction] = neighborIndex
                river[index * DIRECTIONS + direction] = map.hasRiver(hex.coord, neighbor)
            }
        }
        val links = HashMap<Int, MutableList<Int>>()
        map.hexes.forEach { hex ->
            val joined = hex.strait ?: return@forEach
            val at = indexByCoord.getValue(hex.coord)
            val a = indexByCoord.getValue(joined.shoreA)
            val b = indexByCoord.getValue(joined.shoreB)
            links.getOrPut(a) { ArrayList() }.apply {
                add(at)
                add(b)
            }
            links.getOrPut(b) { ArrayList() }.apply {
                add(at)
                add(a)
            }
        }
        bridges = links.mapValues { it.value.toIntArray() }
    }

    /** Index of [coord], or [NONE] if it is off the board. */
    fun indexOf(coord: HexCoord): Int = indexByCoord[coord] ?: NONE

    /** Neighbour of [index] in [direction] (0..5), or [NONE] if it is off the board. */
    fun neighbor(
        index: Int,
        direction: Int,
    ): Int = neighbors[index * DIRECTIONS + direction]

    /** Whether a river runs along the side of [index] in [direction]. */
    fun hasRiver(
        index: Int,
        direction: Int,
    ): Boolean = river[index * DIRECTIONS + direction]

    fun terrainOf(index: Int): Terrain = terrain[index]!!

    fun isMountain(index: Int): Boolean = mountain[index]

    fun isStrait(index: Int): Boolean = strait[index]

    /**
     * The straits [index] is a shore of, as pairs `[strait, opposite shore, strait, opposite shore…]`;
     * empty if it is no strait shore.
     */
    fun bridgesFrom(index: Int): IntArray = bridges[index] ?: NO_BRIDGES

    /** The strait that joins the shores [from] and [to], or [NONE] if no strait joins them. */
    fun straitBetween(
        from: Int,
        to: Int,
    ): Int {
        val links = bridgesFrom(from)
        for (i in links.indices step 2) if (links[i + 1] == to) return links[i]
        return NONE
    }

    /** Index in [nations] of the owner of the territory of [index], or [NONE] for water. */
    fun nationIndexOf(index: Int): Int = nationIndex[index]

    companion object {
        const val NONE = -1
        const val DIRECTIONS = HexDirections.COUNT
        private val NO_BRIDGES = IntArray(0)
    }
}

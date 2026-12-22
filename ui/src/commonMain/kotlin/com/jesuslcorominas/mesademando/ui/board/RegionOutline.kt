package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Offset
import com.jesuslcorominas.mesademando.core.map.HexCoord
import kotlin.math.roundToLong

/**
 * The outline of a set of hexes as closed loops: only the sides between a hex of the set and one
 * outside it. Filling the loops (non-zero rule) paints the same area as filling every hexagon, with a
 * fraction of the vertices, so a renderer that tessellates paths on each zoom does far less work.
 *
 * Each hex contributes its outer sides clockwise, so outer loops turn clockwise and holes the other
 * way round.
 */
object RegionOutline {
    fun loops(
        hexes: Set<HexCoord>,
        geometry: BoardGeometry,
    ): List<List<Offset>> {
        val starts = ArrayList<Offset>()
        val ends = ArrayList<Offset>()
        val byStart = HashMap<Long, MutableList<Int>>()
        for (coord in hexes) {
            for (neighbor in coord.neighbors()) {
                if (neighbor in hexes) continue
                val (a, b) = geometry.sideBetween(coord, neighbor)
                byStart.getOrPut(keyOf(a)) { ArrayList(1) } += starts.size
                starts += a
                ends += b
            }
        }
        val used = BooleanArray(starts.size)
        val loops = ArrayList<List<Offset>>()
        for (first in starts.indices) {
            if (used[first]) continue
            val loop = ArrayList<Offset>()
            var segment = first
            while (!used[segment]) {
                used[segment] = true
                loop += starts[segment]
                val next = byStart[keyOf(ends[segment])]?.firstOrNull { !used[it] } ?: break
                segment = next
            }
            loops += loop
        }
        return loops
    }

    /** Corners shared by neighbouring hexes match to a hundredth of a world pixel. */
    private fun keyOf(p: Offset): Long =
        ((p.x * PRECISION).roundToLong() shl 32) xor ((p.y * PRECISION).roundToLong() and 0xFFFFFFFFL)

    private const val PRECISION = 100f
}

package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.jesuslcorominas.mesademando.core.map.HexCoord
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pointy-top hexes in "world" space: the pixels of the finest relief level, so the tiles and the
 * vector layers share one coordinate system. `core` knows neither the orientation nor the pixels; this
 * class is where they are decided, from the relief manifest alone.
 *
 * Corners are numbered clockwise from the upper right one (-30°): 0 upper right, 1 lower right,
 * 2 bottom, 3 lower left, 4 upper left, 5 top.
 */
class BoardGeometry(
    val hexWidth: Float,
    val hexHeight: Float,
    val originX: Float,
    val originY: Float,
    /** Size of the whole relief frame in world pixels. */
    val width: Float,
    val height: Float,
) {
    private val radius = hexHeight / 2f
    private val cornerDx = FloatArray(6) { i -> radius * cos(angle(i)) }
    private val cornerDy = FloatArray(6) { i -> radius * sin(angle(i)) }

    val bounds: Rect get() = Rect(0f, 0f, width, height)

    fun center(coord: HexCoord): Offset =
        Offset(
            originX + hexWidth * (coord.q + coord.r / 2f),
            originY + coord.r * ROW_STEP * hexHeight,
        )

    fun corner(
        coord: HexCoord,
        index: Int,
    ): Offset {
        val c = center(coord)
        return Offset(c.x + cornerDx[index], c.y + cornerDy[index])
    }

    /** The six corners of [coord], in corner order. */
    fun corners(coord: HexCoord): List<Offset> = List(6) { corner(coord, it) }

    /**
     * End points of the side that [a] shares with its neighbour [b]. Throws if they are not neighbours:
     * a side is always between two adjacent hexes.
     */
    fun sideBetween(
        a: HexCoord,
        b: HexCoord,
    ): Pair<Offset, Offset> {
        val dq = b.q - a.q
        val dr = b.r - a.r
        val first = SIDE_CORNERS.indexOfFirst { it.dq == dq && it.dr == dr }
        require(first >= 0) { "$a and $b are not neighbours" }
        val side = SIDE_CORNERS[first]
        return corner(a, side.from) to corner(a, side.to)
    }

    /** The hex whose area contains [point], in or out of the map. */
    fun hexAt(point: Offset): HexCoord {
        val r = (point.y - originY) / (ROW_STEP * hexHeight)
        val q = (point.x - originX) / hexWidth - r / 2f
        return cubeRound(q, r)
    }

    companion object {
        /** Vertical distance between rows, in hex heights. */
        const val ROW_STEP = 0.75f

        fun of(manifest: ReliefManifest): BoardGeometry {
            val level = manifest.finest
            return BoardGeometry(
                hexWidth = level.hexWidth.toFloat(),
                hexHeight = level.hexHeight.toFloat(),
                originX = level.originX.toFloat(),
                originY = level.originY.toFloat(),
                width = level.width.toFloat(),
                height = level.height.toFloat(),
            )
        }

        private fun angle(index: Int): Float = ((60.0 * index - 30.0) * PI / 180.0).toFloat()

        /** Axial step to a neighbour and the two corners of the side towards it. */
        private class SideCorners(
            val dq: Int,
            val dr: Int,
            val from: Int,
            val to: Int,
        )

        private val SIDE_CORNERS =
            listOf(
                SideCorners(1, 0, 0, 1),
                SideCorners(0, 1, 1, 2),
                SideCorners(-1, 1, 2, 3),
                SideCorners(-1, 0, 3, 4),
                SideCorners(0, -1, 4, 5),
                SideCorners(1, -1, 5, 0),
            )

        private fun cubeRound(
            q: Float,
            r: Float,
        ): HexCoord {
            val s = -q - r
            var rq = q.roundToInt()
            var rr = r.roundToInt()
            val rs = s.roundToInt()
            val dq = abs(rq - q)
            val dr = abs(rr - r)
            val ds = abs(rs - s)
            if (dq > dr && dq > ds) {
                rq = -rr - rs
            } else if (dr > ds) {
                rr = -rq - rs
            }
            return HexCoord(rq, rr)
        }
    }
}

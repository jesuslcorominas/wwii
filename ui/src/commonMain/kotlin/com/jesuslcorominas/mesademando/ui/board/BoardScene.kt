package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexEdge
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round

/**
 * Hexes the game wants highlighted. The board only draws them; which hexes they are is decided
 * elsewhere (the movement interaction gives reach, zones of control and landing coasts).
 */
data class BoardHighlights(
    val reach: Set<HexCoord> = emptySet(),
    /** Hexes in reach where an enemy zone of control stops the counter. */
    val zoneOfControl: Set<HexCoord> = emptySet(),
    val selected: Set<HexCoord> = emptySet(),
    val deployment: Set<HexCoord> = emptySet(),
    /** Coasts the selected counter can get off its carrier onto. */
    val landing: Set<HexCoord> = emptySet(),
    /** Hexes under attack, with the side that defends each, whose colour tints it. */
    val attacked: Map<HexCoord, Side> = emptyMap(),
) {
    val isEmpty: Boolean
        get() =
            reach.isEmpty() &&
                zoneOfControl.isEmpty() &&
                selected.isEmpty() &&
                deployment.isEmpty() &&
                landing.isEmpty() &&
                attacked.isEmpty()

    companion object {
        val NONE = BoardHighlights()
    }
}

/** Paths in world space of what never changes during a game. Built once per map. */
class StaticPaths(
    val seaGrid: ChunkedLines,
    val landGrid: ChunkedLines,
    val coast: ChunkedLines,
    val rivers: ChunkedLines,
    val nationBorders: ChunkedLines,
    val lakes: Path,
    val offPlay: ChunkedPath,
    val offPlayHatch: OffPlayHatch,
    /** The map outside the playable area of a scenario, and its limit; both empty without a region. */
    val outsideScenario: ChunkedPath,
    val scenarioBoundary: ChunkedLines,
) {
    companion object {
        fun of(
            layers: MapLayers,
            geometry: BoardGeometry,
        ): StaticPaths =
            StaticPaths(
                seaGrid = ChunkedLines.ofEdges(layers.seaGrid, geometry),
                landGrid = ChunkedLines.ofEdges(layers.landGrid, geometry),
                coast = ChunkedLines.ofEdges(layers.coast, geometry),
                rivers = ChunkedLines.ofEdges(layers.rivers, geometry),
                nationBorders = ChunkedLines.ofEdges(layers.nationBorders, geometry),
                lakes = hexesPath(layers.lakes, geometry),
                offPlay = ChunkedPath.ofHexes(layers.offPlay, geometry),
                offPlayHatch = OffPlayHatch(layers.offPlay, geometry),
                outsideScenario = ChunkedPath.ofHexes(layers.outsideScenario, geometry),
                scenarioBoundary = ChunkedLines.ofEdges(layers.scenarioBoundary, geometry),
            )
    }
}

/** Paths in world space of what changes with the game: control tints by side and the front. */
class GamePaths(
    val tints: List<Pair<Color, ChunkedPath>>,
    val front: ChunkedLines,
) {
    companion object {
        fun of(
            game: GameLayers,
            geometry: BoardGeometry,
            style: BoardStyle,
        ): GamePaths {
            val bySide = game.control.entries.groupBy({ it.value }, { it.key })
            val tints = bySide.map { (side, coords) -> style.side(side).tint to ChunkedPath.ofHexes(coords, geometry) }
            return GamePaths(tints, ChunkedLines.ofEdges(game.front, geometry))
        }
    }
}

/** Paths in world space of the highlights. */
class HighlightPaths(
    val reach: Path,
    val zoneOfControl: Path,
    val selected: Path,
    val deployment: Path,
    val landing: Path,
    val attacked: List<Pair<Side, Path>>,
    /** Centres in world space of the selected hexes, for the ring around their counter. */
    val selectedCentres: List<Offset>,
) {
    companion object {
        fun of(
            highlights: BoardHighlights,
            geometry: BoardGeometry,
        ): HighlightPaths =
            HighlightPaths(
                reach = hexesPath(highlights.reach, geometry),
                zoneOfControl = hexesPath(highlights.zoneOfControl, geometry),
                selected = hexesPath(highlights.selected, geometry),
                deployment = hexesPath(highlights.deployment, geometry),
                landing = hexesPath(highlights.landing, geometry),
                attacked =
                    highlights.attacked.entries
                        .groupBy({ it.value }, { it.key })
                        .map { (side, coords) -> side to hexesPath(coords, geometry) },
                selectedCentres = highlights.selected.map(geometry::center),
            )
    }
}

/**
 * A move shown before it is played: the [route] from the hex the counter stands on to its destination
 * (both included) and the counter drawn faint at the end ([ghost]), if it is a move of its own.
 */
data class MovePreview(
    val route: List<HexCoord>,
    val ghost: CounterMark? = null,
)

/**
 * The paths in world space of a [MovePreview]: the line through the centres of the route, stopped short
 * of the last one, and the head of the arrow at its end. Built once per preview.
 */
class PreviewPaths(
    val line: Path,
    val head: Path,
    val ghostAt: Offset?,
    val ghost: CounterMark?,
) {
    companion object {
        fun of(
            preview: MovePreview,
            geometry: BoardGeometry,
        ): PreviewPaths? {
            if (preview.route.size < 2) return null
            val points = preview.route.map(geometry::center)
            val last = points.last()
            val before = points[points.size - 2]
            val direction = (last - before) / (last - before).getDistance()
            val tip = last - direction * (geometry.hexWidth * TIP_GAP)
            val line =
                Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size - 1) lineTo(points[i].x, points[i].y)
                    lineTo(tip.x, tip.y)
                }
            val size = geometry.hexWidth * HEAD_SIZE
            val normal = Offset(-direction.y, direction.x)
            val back = tip - direction * size
            val head =
                Path().apply {
                    moveTo(tip.x, tip.y)
                    val left = back + normal * (size * HEAD_WIDTH)
                    val right = back - normal * (size * HEAD_WIDTH)
                    lineTo(left.x, left.y)
                    lineTo(right.x, right.y)
                    close()
                }
            return PreviewPaths(line, head, if (preview.ghost != null) last else null, preview.ghost)
        }

        /** Where the arrow stops before the centre of the last hex, in hex widths. */
        private const val TIP_GAP = 0.45f
        private const val HEAD_SIZE = 0.22f
        private const val HEAD_WIDTH = 0.55f
    }
}

/** Groups [items] in square blocks of the map, by the world point [anchor] gives each. */
private fun <T, C> chunk(
    items: Collection<T>,
    geometry: BoardGeometry,
    anchor: (T) -> Offset,
    make: (List<T>) -> C,
): List<Pair<Rect, C>> {
    val block = geometry.hexWidth * BLOCK_HEXES
    val groups = items.groupBy { item -> anchor(item).let { (it.x / block).toInt() to (it.y / block).toInt() } }
    // A member may reach up to a hex past the edge of its block.
    val margin = geometry.hexHeight
    return groups.map { (key, members) ->
        val bounds =
            Rect(
                key.first * block - margin,
                key.second * block - margin,
                (key.first + 1) * block + margin,
                (key.second + 1) * block + margin,
            )
        bounds to make(members)
    }
}

/** Blocks of this many hexes a side. */
private const val BLOCK_HEXES = 8

/**
 * Filled shapes split into square blocks of the map, so a frame only draws the blocks in view. Zoomed
 * in, most of the map is off screen and is not even handed to the renderer.
 */
class ChunkedPath private constructor(
    private val chunks: List<Pair<Rect, Path>>,
) {
    /** Calls [draw] with each block that touches [view]. */
    fun forEachVisible(
        view: Rect,
        draw: (Path) -> Unit,
    ) {
        for ((bounds, path) in chunks) if (bounds.overlaps(view)) draw(path)
    }

    companion object {
        /** The area of [coords], as the outline of the hexes of each block (see [RegionOutline]). */
        fun ofHexes(
            coords: Collection<HexCoord>,
            geometry: BoardGeometry,
        ): ChunkedPath =
            ChunkedPath(
                chunk(coords, geometry, { geometry.center(it) }) { members ->
                    Path().also { path ->
                        for (loop in RegionOutline.loops(members.toSet(), geometry)) {
                            path.moveTo(loop[0].x, loop[0].y)
                            for (i in 1 until loop.size) path.lineTo(loop[i].x, loop[i].y)
                            path.close()
                        }
                    }
                },
            )
    }
}

/**
 * Loose segments split into square blocks of the map, drawn as a batch of lines: on Android a stroked
 * path is tessellated again whenever the zoom changes, and lines are not.
 */
class ChunkedLines private constructor(
    private val chunks: List<Pair<Rect, FloatArray>>,
) {
    /** Calls [draw] with the coordinates (x, y of each end of each segment) of each block in [view]. */
    fun forEachVisible(
        view: Rect,
        draw: (FloatArray) -> Unit,
    ) {
        for ((bounds, points) in chunks) if (bounds.overlaps(view)) draw(points)
    }

    /** Number of segments. */
    val segmentCount: Int get() = chunks.sumOf { it.second.size } / 4

    companion object {
        fun ofEdges(
            edges: Collection<HexEdge>,
            geometry: BoardGeometry,
        ): ChunkedLines =
            ChunkedLines(
                chunk(edges, geometry, { geometry.center(it.first) }) { members ->
                    val points = ArrayList<Offset>(members.size * 2)
                    for (edge in members) {
                        val (a, b) = geometry.sideBetween(edge.first, edge.second)
                        points += a
                        points += b
                    }
                    points.toCoordinates()
                },
            )

        /** The segments [add] gives for each hex, grouped by the block of the hex. */
        fun perHex(
            coords: Collection<HexCoord>,
            geometry: BoardGeometry,
            add: (MutableList<Offset>, HexCoord) -> Unit,
        ): ChunkedLines =
            ChunkedLines(
                chunk(coords, geometry, { geometry.center(it) }) { members ->
                    ArrayList<Offset>().also { points -> members.forEach { add(points, it) } }.toCoordinates()
                },
            )
    }
}

private fun List<Offset>.toCoordinates(): FloatArray {
    val out = FloatArray(size * 2)
    forEachIndexed { i, p ->
        out[2 * i] = p.x
        out[2 * i + 1] = p.y
    }
    return out
}

/**
 * The 45° hatch of the cells off the map, as segments already cut to each hexagon: no clipping at draw
 * time, which some renderers do in software on every frame. The spacing is kept close to the wanted
 * one on screen by choosing among spacings a power of two apart, all built up front so zooming never
 * builds one mid-gesture.
 */
class OffPlayHatch(
    private val cells: List<HexCoord>,
    private val geometry: BoardGeometry,
) {
    private val base = geometry.hexWidth / BASE_DIVISOR
    private val built = (MIN_EXPONENT..MAX_EXPONENT).associateWith { build(base * 2f.pow(it)) }

    /** The hatch whose spacing in world pixels is closest to [spacing]. */
    fun forSpacing(spacing: Float): ChunkedLines {
        val exponent = round(log2(spacing / base)).toInt().coerceIn(MIN_EXPONENT, MAX_EXPONENT)
        return built.getValue(exponent)
    }

    private fun build(step: Float): ChunkedLines =
        ChunkedLines.perHex(cells, geometry) { points, coord ->
            val corners = geometry.corners(coord)
            // Lines x + y = k · step, which run up and to the right at 45°.
            val sums = corners.map { it.x + it.y }
            var k = ceil(sums.min() / step)
            while (k * step <= sums.max()) {
                cut(corners, k * step)?.let { (a, b) ->
                    points += a
                    points += b
                }
                k += 1f
            }
        }

    /** Where the line x + y = [c] crosses the convex polygon [corners], if it does. */
    private fun cut(
        corners: List<Offset>,
        c: Float,
    ): Pair<Offset, Offset>? {
        val hits = ArrayList<Offset>(2)
        for (i in corners.indices) {
            val p = corners[i]
            val q = corners[(i + 1) % corners.size]
            val fp = p.x + p.y - c
            val fq = q.x + q.y - c
            if ((fp < 0f) == (fq < 0f) || fp == fq) continue
            val t = fp / (fp - fq)
            hits += p + (q - p) * t
            if (hits.size == 2) break
        }
        return if (hits.size == 2) hits[0] to hits[1] else null
    }

    private companion object {
        const val BASE_DIVISOR = 8f

        // From an eighth of a hex down to a quarter of that (the nearest zoom) and up to four hexes.
        const val MIN_EXPONENT = -2
        const val MAX_EXPONENT = 5
    }
}

/** One segment per side of hex. */
fun edgesPath(
    edges: Collection<HexEdge>,
    geometry: BoardGeometry,
): Path {
    val path = Path()
    for (edge in edges) {
        val (a, b) = geometry.sideBetween(edge.first, edge.second)
        path.moveTo(a.x, a.y)
        path.lineTo(b.x, b.y)
    }
    return path
}

/** One closed hexagon per hex. */
fun hexesPath(
    coords: Collection<HexCoord>,
    geometry: BoardGeometry,
): Path {
    val path = Path()
    for (coord in coords) {
        val first = geometry.corner(coord, 0)
        path.moveTo(first.x, first.y)
        for (i in 1 until 6) {
            val p = geometry.corner(coord, i)
            path.lineTo(p.x, p.y)
        }
        path.close()
    }
    return path
}

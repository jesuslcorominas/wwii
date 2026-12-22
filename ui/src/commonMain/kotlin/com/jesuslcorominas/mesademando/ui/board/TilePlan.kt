package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** One relief tile: level [z], column [x], row [y]. */
data class TileKey(
    val z: Int,
    val x: Int,
    val y: Int,
)

/**
 * A tile to draw: its key, its size in its own pixels and where it goes in world space (integer, since
 * every level divides the finest one exactly).
 */
data class PlacedTile(
    val key: TileKey,
    val size: IntSize,
    val worldOffset: IntOffset,
    val worldSize: IntSize,
)

/** Which relief level and which tiles a view needs (`docs/formato-relieve.md`). */
class TilePlan(
    private val manifest: ReliefManifest,
) {
    private val finest = manifest.finest
    private val levels = manifest.levels.sortedBy { it.hexWidth }

    /** The coarsest level, small enough to keep loaded as the fallback under every view. */
    val coarsest: ReliefLevel get() = levels.first()

    /**
     * The smallest level whose hexes are at least [screenPxPerHex] wide, so it is only scaled down; if
     * none is, the finest, scaled up.
     */
    fun levelFor(screenPxPerHex: Float): ReliefLevel =
        levels.firstOrNull { it.hexWidth >= screenPxPerHex } ?: levels.last()

    /** Tiles of [level] that cover [worldViewport], clipped to the relief. */
    fun visibleTiles(
        level: ReliefLevel,
        worldViewport: Rect,
    ): List<PlacedTile> {
        val factor = factorOf(level)
        val ts = manifest.tileSize
        val view = worldViewport.intersect(Rect(0f, 0f, level.width * factor, level.height * factor))
        if (view.width <= 0f || view.height <= 0f) return emptyList()
        val left = floor(view.left / factor / ts).toInt().coerceAtLeast(0)
        val top = floor(view.top / factor / ts).toInt().coerceAtLeast(0)
        val right = floor(view.right / factor / ts).toInt().coerceAtMost(level.columns - 1)
        val bottom = floor(view.bottom / factor / ts).toInt().coerceAtMost(level.rows - 1)
        val tiles = ArrayList<PlacedTile>((right - left + 1) * (bottom - top + 1))
        for (y in top..bottom) {
            for (x in left..right) {
                tiles += place(level, x, y, factor)
            }
        }
        return tiles
    }

    /**
     * How many tiles a cache needs for a viewport of [viewport] screen pixels never to evict one in view:
     * for each level but the coarsest (kept apart, see [TileLoader.pin]), the tiles it can show at the
     * farthest zoom that still uses it, plus a ring of one tile around them for panning, never more than
     * the level has. The largest of those.
     */
    fun cacheCapacity(viewport: Size): Int =
        levels.drop(1).maxOfOrNull { level -> maxVisibleTiles(level, viewport) + ringAround(level, viewport) } ?: 0

    /**
     * The most tiles of [level] a viewport of [viewport] screen pixels can show. A level is used while a
     * hex is wider on screen than in the next coarser level, so at most that zoom out: each screen pixel
     * covers up to `level.hexWidth / coarser.hexWidth` pixels of the level.
     */
    fun maxVisibleTiles(
        level: ReliefLevel,
        viewport: Size,
    ): Int {
        val (columns, rows) = maxTileSpan(level, viewport)
        return columns * rows
    }

    private fun ringAround(
        level: ReliefLevel,
        viewport: Size,
    ): Int {
        val (columns, rows) = maxTileSpan(level, viewport)
        val withRing = minOf(columns + 2, level.columns) * minOf(rows + 2, level.rows)
        return withRing - columns * rows
    }

    private fun maxTileSpan(
        level: ReliefLevel,
        viewport: Size,
    ): Pair<Int, Int> {
        val index = levels.indexOf(level)
        val coarser = levels.getOrNull(index - 1)
        val zoomOut = if (coarser == null) 1.0 else level.hexWidth / coarser.hexWidth
        val ts = manifest.tileSize
        // A span of n pixels can touch up to n / tileSize + 1 tiles, plus one more if it starts mid-tile.
        val columns = (ceil(viewport.width * zoomOut / ts).toInt() + 1).coerceAtMost(level.columns)
        val rows = (ceil(viewport.height * zoomOut / ts).toInt() + 1).coerceAtMost(level.rows)
        return columns to rows
    }

    /** Every tile of [level]. */
    fun allTiles(level: ReliefLevel): List<PlacedTile> {
        val factor = factorOf(level)
        return (0 until level.rows).flatMap { y -> (0 until level.columns).map { x -> place(level, x, y, factor) } }
    }

    private fun factorOf(level: ReliefLevel): Float = (finest.hexWidth / level.hexWidth).toFloat()

    private fun place(
        level: ReliefLevel,
        x: Int,
        y: Int,
        factor: Float,
    ): PlacedTile {
        val ts = manifest.tileSize
        val w = minOf(ts, level.width - x * ts)
        val h = minOf(ts, level.height - y * ts)
        return PlacedTile(
            key = TileKey(level.z, x, y),
            size = IntSize(w, h),
            worldOffset = IntOffset((x * ts * factor).roundToInt(), (y * ts * factor).roundToInt()),
            worldSize = IntSize((w * factor).roundToInt(), (h * factor).roundToInt()),
        )
    }
}

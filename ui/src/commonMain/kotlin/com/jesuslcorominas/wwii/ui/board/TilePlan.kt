package com.jesuslcorominas.wwii.ui.board

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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

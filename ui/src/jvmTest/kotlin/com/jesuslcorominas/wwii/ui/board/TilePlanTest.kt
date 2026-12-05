package com.jesuslcorominas.wwii.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TilePlanTest {
    private val manifest = RealData.manifest
    private val plan = TilePlan(manifest)
    private val levels = manifest.levels.sortedBy { it.hexWidth }

    @Test
    fun theLevelIsTheSmallestThatIsNotScaledUp() {
        assertEquals(levels[0], plan.levelFor(1f))
        assertEquals(levels[0], plan.levelFor(levels[0].hexWidth.toFloat()))
        assertEquals(levels[1], plan.levelFor(levels[0].hexWidth.toFloat() + 0.5f))
        assertEquals(levels.last(), plan.levelFor(levels.last().hexWidth.toFloat()))
        assertEquals(levels.last(), plan.levelFor(levels.last().hexWidth.toFloat() * 3))
    }

    @Test
    fun theWholeWorldNeedsEveryTileOfALevel() {
        val world = RealData.board.geometry.bounds
        for (level in levels) {
            val tiles = plan.visibleTiles(level, world)
            assertEquals(level.columns * level.rows, tiles.size, "level ${level.z}")
            assertEquals(plan.allTiles(level), tiles)
        }
    }

    @Test
    fun tilesCoverTheWorldExactlyAndTheLastOnesAreClipped() {
        val geometry = RealData.board.geometry
        for (level in levels) {
            val tiles = plan.allTiles(level)
            val last = tiles.single { it.key.x == level.columns - 1 && it.key.y == level.rows - 1 }
            assertEquals(level.width - (level.columns - 1) * manifest.tileSize, last.size.width)
            assertEquals(level.height - (level.rows - 1) * manifest.tileSize, last.size.height)
            // A coarser level rounds the frame up to its own pixels: it may pass the edge by less than one of them.
            val factor = (manifest.finest.hexWidth / level.hexWidth).toInt()
            assertTrue(
                last.worldOffset.x + last.worldSize.width - geometry.width.toInt() in 0 until factor,
                "right edge of level ${level.z}",
            )
            assertTrue(
                last.worldOffset.y + last.worldSize.height - geometry.height.toInt() in 0 until factor,
                "bottom edge of level ${level.z}",
            )
            for (tile in tiles) {
                val right = tiles.firstOrNull { it.key.x == tile.key.x + 1 && it.key.y == tile.key.y }
                if (right !=
                    null
                ) {
                    assertEquals(
                        tile.worldOffset.x + tile.worldSize.width,
                        right.worldOffset.x,
                        "gap after ${tile.key}",
                    )
                }
            }
        }
    }

    @Test
    fun aSmallViewNeedsOnlyTheTilesUnderIt() {
        val finest = levels.last()
        val corner = plan.visibleTiles(finest, Rect(10f, 10f, 100f, 100f))
        assertEquals(listOf(TileKey(finest.z, 0, 0)), corner.map { it.key })

        val ts = manifest.tileSize.toFloat()
        val across = plan.visibleTiles(finest, Rect(ts - 10f, ts - 10f, ts + 10f, ts + 10f))
        assertEquals(
            setOf(
                TileKey(finest.z, 0, 0),
                TileKey(finest.z, 1, 0),
                TileKey(finest.z, 0, 1),
                TileKey(finest.z, 1, 1),
            ),
            across
                .map {
                    it.key
                }.toSet(),
        )
    }

    @Test
    fun aViewOutsideTheReliefNeedsNoTiles() {
        val world = RealData.board.geometry.bounds
        assertTrue(plan.visibleTiles(levels.last(), Rect(world.right + 10, 0f, world.right + 500, 400f)).isEmpty())
        assertTrue(plan.visibleTiles(levels.last(), Rect(-500f, -500f, -10f, -10f)).isEmpty())
    }

    @Test
    fun everyTileOfTheManifestExistsAmongTheResources() {
        for (level in levels) {
            for (tile in plan.allTiles(level)) {
                val path = "${RealData.board.reliefDir}/${manifest.tilePath(tile.key.z, tile.key.x, tile.key.y)}"
                val file = java.io.File(requireNotNull(System.getProperty("wwii.uiResourcesDir")), path)
                assertTrue(file.isFile, "missing $path")
            }
        }
    }

    @Test
    fun theCacheHoldsEveryTileAnyViewCanShow() {
        val geometry = RealData.board.geometry
        val world = Size(geometry.width, geometry.height)
        // Desktop full HD and 1440p, a phone in both orientations and a tablet.
        val viewports =
            listOf(Size(1920f, 1080f), Size(2560f, 1440f), Size(1080f, 2400f), Size(2400f, 1080f), Size(2048f, 1536f))
        for (viewport in viewports) {
            val capacity = plan.cacheCapacity(viewport)
            val limits = CameraLimits(viewport, world, geometry.hexWidth, maxHexPx = 96f * 3f)
            var largest = 0
            val steps = 120
            for (step in 0..steps) {
                val scale = limits.minScale * (limits.maxScale / limits.minScale).pow(step / steps.toFloat())
                val hexPx = geometry.hexWidth * scale
                val level = plan.levelFor(hexPx)
                for (gx in 0..8) {
                    for (gy in 0..8) {
                        val centre = Offset(world.width * gx / 8f, world.height * gy / 8f)
                        val view = limits.centreOn(centre, hexPx).worldViewport(viewport)
                        if (level != plan.coarsest) largest = maxOf(largest, plan.visibleTiles(level, view).size)
                    }
                }
            }
            assertTrue(largest <= capacity, "$viewport shows up to $largest tiles, cache holds $capacity")
        }
    }

    @Test
    fun theCacheCoversTheFinestLevelOfALargeScreen() {
        val finest = levels.last()
        // Full HD at the farthest zoom that still uses the finest level sees most of it.
        val capacity = plan.cacheCapacity(Size(1920f, 1080f))
        assertTrue(capacity >= plan.maxVisibleTiles(finest, Size(1920f, 1080f)))
        assertTrue(capacity <= levels.drop(1).maxOf { it.columns * it.rows }, "never more than a whole level")
    }
}

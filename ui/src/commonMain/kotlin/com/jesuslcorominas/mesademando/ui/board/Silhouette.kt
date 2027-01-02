package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path

/**
 * Provisional type symbols of a counter, on its 64-unit design grid: solid shapes in the side's ink and
 * holes (wheels, cockpit, waterline) in the body colour. Simplified on purpose: the final art is #32.
 */
class Silhouette private constructor(
    val name: String,
    build: () -> Pair<Path, Path>,
) {
    // Built on first draw: tests read the style without a graphics backend.
    private val paths by lazy(build)

    val solid: Path get() = paths.first
    val holes: Path get() = paths.second

    companion object {
        private const val TANK = "tank"
        private const val SHIP = "ship"
        private const val PLANE = "plane"

        /** Names the board style can give to a counter type. */
        val NAMES: Set<String> = setOf(TANK, SHIP, PLANE)

        fun named(name: String): Silhouette =
            when (name) {
                TANK -> Silhouette(name, ::tank)
                SHIP -> Silhouette(name, ::ship)
                PLANE -> Silhouette(name, ::plane)
                else -> throw IllegalArgumentException("Unknown silhouette $name")
            }

        // Land: tank in profile facing right, about 48 × 26 centred on (32, 44).
        private fun tank(): Pair<Path, Path> {
            val solid = Path()
            solid.polygon(22f to 31f, 38f to 31f, 40f to 38f, 20f to 38f)
            solid.polygon(38f to 33f, 56f to 33f, 56f to 36f, 38f to 36f)
            solid.polygon(10f to 38f, 52f to 38f, 56f to 45f, 52f to 52f, 12f to 52f, 8f to 45f)
            val holes = Path()
            for (x in listOf(15f, 22f, 29f, 36f, 43f, 50f)) holes.circle(x, 47.5f, 2.6f)
            return solid to holes
        }

        // Sea: warship in profile with turrets fore and aft, bridge and funnel.
        private fun ship(): Pair<Path, Path> {
            val solid = Path()
            solid.polygon(8f to 48f, 56f to 48f, 51f to 56f, 13f to 56f)
            solid.polygon(24f to 41f, 39f to 41f, 39f to 48f, 24f to 48f)
            solid.polygon(27f to 35f, 34f to 35f, 34f to 41f, 27f to 41f)
            solid.polygon(36f to 36f, 40f to 36f, 40f to 41f, 36f to 41f)
            solid.polygon(13f to 44f, 20f to 44f, 20f to 48f, 13f to 48f)
            solid.polygon(44f to 44f, 51f to 44f, 51f to 48f, 44f to 48f)
            solid.polygon(8f to 44.5f, 13f to 44.5f, 13f to 46f, 8f to 46f)
            solid.polygon(51f to 44.5f, 56f to 44.5f, 56f to 46f, 51f to 46f)
            val holes = Path()
            holes.polygon(11f to 51f, 53f to 51f, 53f to 52.5f, 11f to 52.5f)
            return solid to holes
        }

        // Air: fighter seen from above, nose up, about 41 × 30 centred on (32, 46).
        private fun plane(): Pair<Path, Path> {
            val solid = Path()
            solid.polygon(30f to 32f, 34f to 32f, 35f to 58f, 29f to 58f)
            solid.polygon(11.5f to 47f, 30f to 41f, 34f to 41f, 52.5f to 47f, 52.5f to 50.5f, 11.5f to 50.5f)
            solid.polygon(24f to 56f, 40f to 56f, 40f to 60f, 24f to 60f)
            solid.polygon(26f to 31f, 38f to 31f, 38f to 32.5f, 26f to 32f)
            val holes = Path()
            holes.addOval(Rect(30.4f, 36f, 33.6f, 42f))
            return solid to holes
        }

        private fun Path.polygon(vararg points: Pair<Float, Float>) {
            moveTo(points[0].first, points[0].second)
            for (i in 1 until points.size) lineTo(points[i].first, points[i].second)
            close()
        }

        private fun Path.circle(
            x: Float,
            y: Float,
            r: Float,
        ) {
            addOval(Rect(Offset(x, y), r))
        }
    }
}

package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Offset
import com.jesuslcorominas.mesademando.core.map.HexCoord
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoardGeometryTest {
    private val manifest = RealData.manifest
    private val geometry = RealData.board.geometry
    private val map = RealData.board.context.map

    @Test
    fun hexCentresFollowTheManifestFormulaOnEveryLevel() {
        val finest = manifest.finest
        for (level in manifest.levels) {
            val factor = finest.hexWidth / level.hexWidth
            for (hex in map.hexes) {
                val (q, r) = hex.coord.q to hex.coord.r
                val x = level.originX + level.hexWidth * (q + r / 2.0)
                val y = level.originY + r * 0.75 * level.hexHeight
                val centre = geometry.center(hex.coord)
                assertClose(x * factor, centre.x.toDouble(), "x of ${hex.coord} on level ${level.z}")
                assertClose(y * factor, centre.y.toDouble(), "y of ${hex.coord} on level ${level.z}")
            }
        }
    }

    @Test
    fun everyHexOfTheMapLiesInsideTheReliefFrame() {
        for (hex in map.hexes) {
            assertTrue(geometry.bounds.contains(geometry.center(hex.coord)), "${hex.coord} is outside the relief")
        }
    }

    @Test
    fun pixelToHexIsTheInverseOfHexToPixelForTheWholeMap() {
        for (hex in map.hexes) {
            assertEquals(hex.coord, geometry.hexAt(geometry.center(hex.coord)))
        }
    }

    @Test
    fun pointsNearTheCornersStayInTheirHexAndPointsPastASideFallInTheNeighbour() {
        for (hex in map.hexes) {
            val centre = geometry.center(hex.coord)
            for (i in 0 until 6) {
                val inside = centre + (geometry.corner(hex.coord, i) - centre) * 0.9f
                assertEquals(hex.coord, geometry.hexAt(inside), "corner $i of ${hex.coord}")
            }
            for (neighbor in hex.coord.neighbors()) {
                val (a, b) = geometry.sideBetween(hex.coord, neighbor)
                val middle = (a + b) / 2f
                val past = middle + (middle - centre) * 0.1f
                assertEquals(neighbor, geometry.hexAt(past), "past the side from ${hex.coord} to $neighbor")
            }
        }
    }

    @Test
    fun theSideBetweenTwoHexesIsTheSameFromEitherHex() {
        val a = HexCoord(10, 10)
        for (b in a.neighbors()) {
            val (p, q) = geometry.sideBetween(a, b)
            val (r, s) = geometry.sideBetween(b, a)
            assertTrue(close(p, s) && close(q, r), "side $a|$b")
        }
    }

    private fun close(
        a: Offset,
        b: Offset,
    ) = (a - b).getDistance() < 1e-3f

    private fun assertClose(
        expected: Double,
        actual: Double,
        what: String,
    ) = assertTrue(abs(expected - actual) < 1e-2, "$what: expected $expected, was $actual")
}

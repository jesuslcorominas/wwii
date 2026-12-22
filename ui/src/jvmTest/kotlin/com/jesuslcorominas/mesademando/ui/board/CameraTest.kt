package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CameraTest {
    private val geometry = RealData.board.geometry
    private val world = Rect(0f, 0f, geometry.width, geometry.height)
    private val phone = CameraLimits(Size(2400f, 1080f), world, geometry.hexWidth, maxHexPx = 96f * 2.75f)
    private val portrait = CameraLimits(Size(1080f, 1200f), world, geometry.hexWidth, maxHexPx = 96f * 2.75f)

    @Test
    fun fittingShowsTheWholeWorldCentred() {
        for (limits in listOf(phone, portrait)) {
            val fit = limits.fit()
            val view = fit.worldViewport(limits.viewport)
            assertTrue(
                view.left <= 0f && view.top <= 0f && view.right >= world.width && view.bottom >= world.height,
                "$view",
            )
            val centre = fit.toScreen(Offset(world.width / 2, world.height / 2))
            assertClose(limits.viewport.width / 2, centre.x)
            assertClose(limits.viewport.height / 2, centre.y)
        }
    }

    @Test
    fun zoomingKeepsThePointUnderTheFocusInPlace() {
        val start = phone.centreOn(Offset(world.width / 2, world.height / 2), hexPx = 120f)
        val focus = Offset(900f, 400f)
        val anchor = start.toWorld(focus)
        for (factor in listOf(1.5f, 0.8f, 1.1f)) {
            val zoomed = phone.zoomAround(start, focus, factor)
            assertClose(start.scale * factor, zoomed.scale)
            val moved = zoomed.toScreen(anchor)
            assertClose(focus.x, moved.x)
            assertClose(focus.y, moved.y)
        }
    }

    @Test
    fun zoomStaysBetweenTheWholeMapAndTheLargestHex() {
        val fit = phone.fit()
        assertEquals(phone.minScale, phone.zoomAround(fit, Offset.Zero, 0.1f).scale)
        val near = phone.zoomAround(fit, Offset(1200f, 540f), 1000f)
        assertEquals(phone.maxScale, near.scale)
        assertClose(96f * 2.75f, geometry.hexWidth * near.scale)
    }

    @Test
    fun theViewNeverGoesMoreThanHalfAHexPastTheEdge() {
        val near = phone.centreOn(Offset(0f, 0f), hexPx = 150f)
        val farOut = phone.panBy(near, Offset(100_000f, 100_000f))
        val view = farOut.worldViewport(phone.viewport)
        assertClose(-geometry.hexWidth / 2, view.left)
        assertClose(-geometry.hexWidth / 2, view.top)

        val otherWay = phone.panBy(near, Offset(-100_000f, -100_000f))
        val view2 = otherWay.worldViewport(phone.viewport)
        assertClose(world.width + geometry.hexWidth / 2, view2.right)
        assertClose(world.height + geometry.hexWidth / 2, view2.bottom)
    }

    /** A part of the world away from its origin, as the playable area of a scenario. */
    private val area = Rect(4000f, 2500f, 6000f, 3700f)
    private val framed = CameraLimits(Size(2400f, 1080f), area, geometry.hexWidth, maxHexPx = 96f * 2.75f)

    @Test
    fun fittingAnAreaFramesItCentredInTheProportionOfTheWindow() {
        val fit = framed.fit()
        val view = fit.worldViewport(framed.viewport)
        assertTrue(view.left <= area.left && view.top <= area.top, "$view")
        assertTrue(view.right >= area.right && view.bottom >= area.bottom, "$view")
        val centre = fit.toScreen(area.center)
        assertClose(framed.viewport.width / 2, centre.x)
        assertClose(framed.viewport.height / 2, centre.y)
        // The limiting axis keeps exactly half a hex on each side.
        assertClose(area.height + geometry.hexWidth, view.height)
    }

    @Test
    fun theViewNeverGoesMoreThanHalfAHexPastTheArea() {
        val near = framed.centreOn(area.center, hexPx = 150f)
        val farOut = framed.panBy(near, Offset(100_000f, 100_000f))
        val view = farOut.worldViewport(framed.viewport)
        assertClose(area.left - geometry.hexWidth / 2, view.left)
        assertClose(area.top - geometry.hexWidth / 2, view.top)

        val otherWay = framed.panBy(near, Offset(-100_000f, -100_000f))
        val view2 = otherWay.worldViewport(framed.viewport)
        assertClose(area.right + geometry.hexWidth / 2, view2.right)
        assertClose(area.bottom + geometry.hexWidth / 2, view2.bottom)

        // Zooming out stops when the area and its margin fill the window.
        assertEquals(framed.minScale, framed.zoomAround(near, Offset.Zero, 0.0001f).scale)
    }

    private fun assertClose(
        expected: Float,
        actual: Float,
    ) = assertTrue(kotlin.math.abs(expected - actual) < 0.05f, "expected $expected, was $actual")
}

package com.jesuslcorominas.mesademando.mapeditor.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class CalibrationTest {
    @Test
    fun nonFiniteValuesAreRejected() {
        assertFailsWith<IllegalArgumentException> { Calibration(originX = Double.POSITIVE_INFINITY) }
        assertFailsWith<IllegalArgumentException> { Calibration(originY = Double.NaN) }
        assertFailsWith<IllegalArgumentException> { Calibration(hexWidth = Double.POSITIVE_INFINITY) }
        assertFailsWith<IllegalArgumentException> { Calibration(hexHeight = Double.NaN) }
        assertFailsWith<IllegalArgumentException> { Calibration(imageOpacity = Float.NaN) }
        assertFailsWith<IllegalArgumentException> { Calibration(dataOpacity = Float.POSITIVE_INFINITY) }
    }

    @Test
    fun valuesOutOfRangeAreRejected() {
        assertFailsWith<IllegalArgumentException> { Calibration(hexWidth = 1e306) }
        assertFailsWith<IllegalArgumentException> { Calibration(hexHeight = Calibration.MAX_HEX_SIZE + 1) }
        assertFailsWith<IllegalArgumentException> { Calibration(hexWidth = 1e-300) }
        assertFailsWith<IllegalArgumentException> { Calibration(originX = 1e308) }
        assertFailsWith<IllegalArgumentException> { Calibration(originY = -Calibration.MAX_ORIGIN - 1) }
        Calibration(
            originX = -Calibration.MAX_ORIGIN,
            originY = Calibration.MAX_ORIGIN,
            hexWidth = Calibration.MAX_HEX_SIZE,
            hexHeight = Calibration.MIN_HEX_SIZE,
        )
    }

    @Test
    fun aSidecarWithAnOverflowingNumberDoesNotDecode() {
        assertFailsWith<IllegalArgumentException> { Calibration.decode("""{"hexWidth": 1e999}""") }
    }

    @Test
    fun resizingKeepsTheRatioOnlyWhenAsked() {
        val c = Calibration(hexWidth = 40.0, hexHeight = 50.0)
        assertEquals(Calibration(hexWidth = 80.0, hexHeight = 100.0), c.withHexWidth(80.0, keepRatio = true))
        assertEquals(Calibration(hexWidth = 80.0, hexHeight = 50.0), c.withHexWidth(80.0, keepRatio = false))
        assertEquals(Calibration(hexWidth = 20.0, hexHeight = 25.0), c.withHexHeight(25.0, keepRatio = true))
        assertEquals(Calibration(hexWidth = 40.0, hexHeight = 25.0), c.withHexHeight(25.0, keepRatio = false))
    }

    @Test
    fun aSizeWhoseLinkedSideGoesOutOfRangeIsRefused() {
        val c = Calibration(hexWidth = 40.0, hexHeight = 50.0)
        assertNull(c.withHexWidth(1.7e308, keepRatio = true))
        assertNull(c.withHexWidth(1e306, keepRatio = true))
        assertNull(c.withHexHeight(Double.POSITIVE_INFINITY, keepRatio = false))
        assertNull(c.withHexWidth(0.0, keepRatio = false))
        // 9000 is in range, but its linked height (11250) is not.
        assertNull(c.withHexWidth(9000.0, keepRatio = true))
        assertEquals(9000.0, c.withHexWidth(9000.0, keepRatio = false)?.hexWidth)
    }

    @Test
    fun theOriginStaysInRange() {
        val c = Calibration()
        assertNull(c.withOrigin(1e308, 0.0))
        assertNull(c.withOrigin(0.0, Double.NaN))
        assertEquals(Calibration(originX = -5.0, originY = 7.0), c.withOrigin(-5.0, 7.0))
    }

    @Test
    fun anyValidCalibrationEncodesAndDecodes() {
        val c = Calibration(originX = -1e6, hexWidth = 1e4, hexHeight = 1.0, imageOpacity = 0f)
        assertEquals(c, Calibration.decode(c.encode()))
    }
}

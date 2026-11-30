package com.jesuslcorominas.wwii.mapeditor.model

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
    fun aSizeWhoseLinkedSideOverflowsIsRefused() {
        val c = Calibration(hexWidth = 40.0, hexHeight = 50.0)
        assertNull(c.withHexWidth(1.7e308, keepRatio = true))
        assertNull(c.withHexHeight(Double.POSITIVE_INFINITY, keepRatio = false))
        assertNull(c.withHexWidth(0.0, keepRatio = false))
        assertEquals(1.7e308, c.withHexWidth(1.7e308, keepRatio = false)?.hexWidth)
    }

    @Test
    fun anyValidCalibrationEncodesAndDecodes() {
        val c = Calibration(originX = -1e300, hexWidth = 1.7e308, hexHeight = 1e-3, imageOpacity = 0f)
        assertEquals(c, Calibration.decode(c.encode()))
    }
}

package com.jesuslcorominas.mesademando.ui.board

import com.jesuslcorominas.mesademando.core.map.HexCoord
import kotlin.test.Test
import kotlin.test.assertEquals

class RegionOutlineTest {
    private val geometry = RealData.board.geometry

    private fun outerSides(hexes: Set<HexCoord>) = hexes.sumOf { c -> c.neighbors().count { it !in hexes } }

    @Test
    fun oneHexIsOneLoopOfSixCorners() {
        val loops = RegionOutline.loops(setOf(HexCoord(5, 5)), geometry)
        assertEquals(1, loops.size)
        assertEquals(6, loops.single().size)
    }

    @Test
    fun aRingOfHexesHasAnOuterLoopAndAHole() {
        val ring = HexCoord(10, 10).neighbors().toSet()
        val loops = RegionOutline.loops(ring, geometry)
        assertEquals(2, loops.size)
        assertEquals(outerSides(ring), loops.sumOf { it.size })
    }

    @Test
    fun theOutlineOfEveryTerritoryUsesExactlyItsOuterSides() {
        val map = RealData.board.context.map
        for (territory in map.territories) {
            val hexes = map.hexesOf(territory.id).toSet()
            val loops = RegionOutline.loops(hexes, geometry)
            assertEquals(outerSides(hexes), loops.sumOf { it.size }, territory.id.value)
        }
    }
}

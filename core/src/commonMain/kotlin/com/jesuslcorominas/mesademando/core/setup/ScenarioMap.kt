package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.TerritoryId

/** The playable area of a scenario as a map of its own. */
object ScenarioMap {
    /**
     * The part of [map] a game of a scenario with [region] is played on: the land hexes of those territories,
     * the sea and lake hexes next to any of them, the territories themselves, the rivers between two hexes that
     * stay, and the straits whose two shores stay (one with a shore left out is plain sea). It keeps the id and
     * the name of [map], so a game still refers to the map it was written for. Without a region, [map] itself.
     *
     * The result is built with [HexMap.build], so it is a valid map like any other.
     */
    fun crop(
        map: HexMap,
        region: List<TerritoryId>?,
    ): HexMap {
        if (region == null) return map
        val territories = region.toSet()
        val land = map.hexes.filter { it.territory in territories }
        val landCoords = land.map { it.coord }.toSet()
        val water =
            map.hexes.filter { hex ->
                !hex.isLand && hex.coord.neighbors().any { it in landCoords }
            }
        val kept = (land + water).map { it.coord }.toSet()
        val hexes =
            map.hexes
                .filter { it.coord in kept }
                .map { hex ->
                    val strait = hex.strait
                    if (strait != null && !kept.containsAll(strait.shores)) hex.copy(strait = null) else hex
                }
        return HexMap.build(
            id = map.id,
            name = map.name,
            territories = map.territories.filter { it.id in territories },
            hexes = hexes,
            rivers = map.rivers.filter { it.first in kept && it.second in kept }.map { it.first to it.second },
        )
    }
}

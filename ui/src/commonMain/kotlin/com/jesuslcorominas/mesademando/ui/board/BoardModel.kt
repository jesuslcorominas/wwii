package com.jesuslcorominas.mesademando.ui.board

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.NationRole
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.conquest.Conquest
import com.jesuslcorominas.mesademando.core.conquest.TerritoryStatus
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.CityKind
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexEdge
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith
import kotlin.math.ceil
import kotlin.math.floor

/** A city on the board. */
data class CityMark(
    val id: CityId,
    val coord: HexCoord,
    val name: String,
    val kind: CityKind,
)

/** A playable strait: its sea hex and the two shores it joins. */
data class StraitMark(
    val coord: HexCoord,
    val shoreA: HexCoord,
    val shoreB: HexCoord,
)

/**
 * What of the map never changes during a game, read from the [HexMap] alone: sides of hex by kind,
 * lakes, cells of the relief frame that are not on the map, mountains, straits and cities.
 */
class MapLayers(
    /** Sides between two sea hexes, or a sea hex and the edge of the map. */
    val seaGrid: List<HexEdge>,
    /** Sides between two land hexes, or a land hex and the edge of the map. */
    val landGrid: List<HexEdge>,
    /** Sides between land and sea or lake: the coast by hex side. */
    val coast: List<HexEdge>,
    /** Sides between two land hexes of different nations. */
    val nationBorders: List<HexEdge>,
    /** Game rivers, on sides between two land hexes. */
    val rivers: List<HexEdge>,
    val lakes: List<HexCoord>,
    /** Cells of the relief frame that are not hexes of the map. */
    val offPlay: List<HexCoord>,
    val mountains: List<HexCoord>,
    val straits: List<StraitMark>,
    val cities: List<CityMark>,
    /** Hexes of the map that are land. */
    val land: List<HexCoord>,
    /** Hexes of the map outside the playable area of a scenario, under a veil; empty without a region. */
    val outsideScenario: List<HexCoord> = emptyList(),
    /** Sides between the playable area of a scenario and the rest: its limit. Empty without a region. */
    val scenarioBoundary: List<HexEdge> = emptyList(),
) {
    companion object {
        /**
         * The layers of [map], the whole map. [playable] is the map the game is played on: the playable area of a
         * scenario, or [map] itself, and then there is nothing outside it.
         */
        fun of(
            map: HexMap,
            geometry: BoardGeometry,
            playable: HexMap = map,
        ): MapLayers {
            // A scenario with a region plays on a map of its own; without one, on this very map.
            val hasRegion = playable !== map
            val seaGrid = ArrayList<HexEdge>()
            val landGrid = ArrayList<HexEdge>()
            val coast = ArrayList<HexEdge>()
            val borders = ArrayList<HexEdge>()
            val hexes = map.hexes.sortedWith(compareBy({ it.coord.r }, { it.coord.q }))
            for (hex in hexes) {
                for (neighbor in hex.coord.neighbors()) {
                    val other = map.hex(neighbor)
                    // Each side once: from the smaller coordinate, or from the only hex of the map.
                    if (other != null && compare(hex.coord, neighbor) > 0) continue
                    val edge = HexEdge.of(hex.coord, neighbor)
                    when {
                        other == null ->
                            if (hex.isLand) {
                                landGrid += edge
                            } else if (hex.terrain ==
                                Terrain.SEA
                            ) {
                                seaGrid += edge
                            }
                        hex.isLand && other.isLand -> {
                            landGrid += edge
                            if (nationOf(map, hex.territory) != nationOf(map, other.territory)) borders += edge
                        }
                        hex.isLand || other.isLand -> coast += edge
                        hex.terrain == Terrain.SEA && other.terrain == Terrain.SEA -> seaGrid += edge
                    }
                }
            }
            return MapLayers(
                seaGrid = seaGrid,
                landGrid = landGrid,
                coast = coast,
                nationBorders = borders,
                rivers = map.rivers.sortedBy { it.toString() },
                lakes = hexes.filter { it.terrain == Terrain.LAKE }.map { it.coord },
                offPlay = frameCells(geometry).filter { it !in map },
                mountains = hexes.filter { it.mountain }.map { it.coord },
                straits = hexes.mapNotNull { h -> h.strait?.let { StraitMark(h.coord, it.shoreA, it.shoreB) } },
                cities = hexes.mapNotNull { h -> h.city?.let { CityMark(it.id, h.coord, it.name, it.kind) } },
                land = hexes.filter { it.isLand }.map { it.coord },
                outsideScenario = if (hasRegion) hexes.map { it.coord }.filter { it !in playable } else emptyList(),
                scenarioBoundary = if (hasRegion) boundaryOf(playable) else emptyList(),
            )
        }

        /** Sides between a hex of [area] and one that is not, each once, in hex order. */
        private fun boundaryOf(area: HexMap): List<HexEdge> =
            area.hexes
                .map { it.coord }
                .sortedWith(compareBy({ it.r }, { it.q }))
                .flatMap { coord -> coord.neighbors().filter { it !in area }.map { HexEdge.of(coord, it) } }

        private fun nationOf(
            map: HexMap,
            territory: TerritoryId?,
        ): NationId? = territory?.let { map.territory(it)?.nation }

        private fun compare(
            a: HexCoord,
            b: HexCoord,
        ): Int = if (a.r != b.r) a.r.compareTo(b.r) else a.q.compareTo(b.q)

        /** Every hex whose centre falls inside the relief frame. */
        fun frameCells(geometry: BoardGeometry): List<HexCoord> {
            val rowStep = BoardGeometry.ROW_STEP * geometry.hexHeight
            val rows = ceil((geometry.height - geometry.originY) / rowStep).toInt()
            val cells = ArrayList<HexCoord>()
            for (r in 0..rows) {
                val y = geometry.originY + r * rowStep
                if (y < 0f || y > geometry.height) continue
                val qMin = floor(-geometry.originX / geometry.hexWidth - r / 2f).toInt()
                val qMax = ceil((geometry.width - geometry.originX) / geometry.hexWidth - r / 2f).toInt()
                for (q in qMin..qMax) {
                    val x = geometry.originX + geometry.hexWidth * (q + r / 2f)
                    if (x in 0f..geometry.width) cells += HexCoord(q, r)
                }
            }
            return cells
        }
    }
}

/** One counter on the board: the nation and side it belongs to and its type. */
data class CounterMark(
    val nation: NationId,
    val side: Side,
    val type: CounterType,
)

/**
 * The counters of one hex: the one on top and how many there are, with the states DESIGN marks on it
 * («Fichas», «Estados»): it has [moved] this turn, it carries [aboard] counters, or it [mustFight].
 */
data class CounterStack(
    val coord: HexCoord,
    val top: CounterMark,
    val count: Int,
    val moved: Boolean = false,
    val aboard: Int = 0,
    val mustFight: Boolean = false,
)

/**
 * What of the board depends on the game: which side controls each land hex, the front, the objective
 * cities and the counters. Derived from the state with the public queries of `core`; the interface
 * decides no rule.
 */
class GameLayers(
    /** Side that controls each land hex, if any. */
    val control: Map<HexCoord, Side>,
    /** Sides between land hexes controlled by sides that are not allied. */
    val front: List<HexEdge>,
    val objectives: Set<CityId>,
    val stacks: List<CounterStack>,
    /** National capitals of the major nations of the catalog: their labels go before those of other capitals. */
    val majorCapitals: Set<CityId> = emptySet(),
) {
    companion object {
        /**
         * The layers of [state]. [majorCapitals] depends only on [context]: a caller that keeps it between states
         * passes it, so it is not worked out again on each change.
         */
        fun of(
            context: GameContext,
            state: GameState,
            map: MapLayers,
            majorCapitals: Set<CityId> = majorCapitalsOf(context),
        ): GameLayers {
            val control = controlOf(context, state, map)
            val front =
                map.landGrid.filter { edge ->
                    val a = control[edge.first]
                    val b = control[edge.second]
                    a != null && b != null && a != b && !a.isAlliedWith(b)
                }
            return GameLayers(
                control = control,
                front = front,
                objectives = objectivesOf(context),
                stacks = stacksOf(context, state),
                majorCapitals = majorCapitals,
            )
        }

        /**
         * The cities named by the city victory conditions of the game (those of the scenario or of the rules).
         * A game without them has no objective cities to mark.
         */
        fun objectivesOf(context: GameContext): Set<CityId> =
            context.cityVictory
                .flatMap { it.cities }
                .toSet()

        /**
         * The national capitals in the territory of a nation of the catalog with the major role, on the whole map:
         * outside the playable area of a scenario too, where their labels are still drawn.
         */
        fun majorCapitalsOf(context: GameContext): Set<CityId> =
            context.fullMap.hexes
                .mapNotNull { hex ->
                    val city = hex.city?.takeIf { it.kind == CityKind.NATIONAL_CAPITAL } ?: return@mapNotNull null
                    val nation = context.fullMap.territoryAt(hex.coord)?.nation ?: return@mapNotNull null
                    city.id.takeIf { context.catalog.nation(nation)?.role == NationRole.MAJOR }
                }.toSet()

        /**
         * A hex with a city belongs to the side that controls the city. Any other land hex belongs to
         * the side of its territory's nation, unless the territory is conquered: then to the side that
         * holds its cities.
         */
        private fun controlOf(
            context: GameContext,
            state: GameState,
            map: MapLayers,
        ): Map<HexCoord, Side> {
            val hexMap = context.map
            val conqueror = HashMap<TerritoryId, Side?>()
            val control = HashMap<HexCoord, Side>(map.land.size)
            for (coord in map.land) {
                val hex = hexMap.hex(coord) ?: continue
                val city = hex.city
                val side =
                    if (city != null) {
                        state.controllerOf(city.id)
                    } else {
                        val territoryId = hex.territory ?: continue
                        val territory = hexMap.territory(territoryId) ?: continue
                        val holder = conqueror.getOrPut(territoryId) { conquerorOf(context, state, territoryId) }
                        holder ?: state.sideOfOrNull(territory.nation)
                    }
                if (side != null) control[coord] = side
            }
            return control
        }

        /** The side holding every city of a conquered territory, or null if it is not conquered. */
        private fun conquerorOf(
            context: GameContext,
            state: GameState,
            territory: TerritoryId,
        ): Side? {
            if (Conquest.statusOf(context, state, territory) != TerritoryStatus.CONQUERED) return null
            val sides =
                context.map
                    .hexesOf(territory)
                    .mapNotNull {
                        context.map
                            .hex(it)
                            ?.city
                            ?.let { city -> state.controllerOf(city.id) }
                    }.distinct()
            return sides.singleOrNull()
        }

        private fun stacksOf(
            context: GameContext,
            state: GameState,
        ): List<CounterStack> {
            val byHex = LinkedHashMap<HexCoord, MutableList<CounterId>>()
            for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
                val onMap = location as? CounterLocation.OnMap ?: continue
                byHex.getOrPut(onMap.hex) { ArrayList() } += id
            }
            // Obliged while the engine says so: on the board, not fought and with an open target.
            val obliged = Combat.openObligations(context, state).keys
            val aboard = HashMap<CounterId, Int>()
            for (location in state.counters.values) {
                if (location is CounterLocation.Aboard) aboard[location.carrier] = (aboard[location.carrier] ?: 0) + 1
            }
            return byHex.mapNotNull { (coord, ids) ->
                val top = ids.first()
                val counter = context.counter(top) ?: return@mapNotNull null
                val side = state.sideOfOrNull(counter.nation) ?: return@mapNotNull null
                CounterStack(
                    coord = coord,
                    top = CounterMark(counter.nation, side, counter.type),
                    count = ids.size,
                    moved = state.movement.hasMoved(top),
                    aboard = aboard[top] ?: 0,
                    mustFight = top in obliged,
                )
            }
        }
    }
}

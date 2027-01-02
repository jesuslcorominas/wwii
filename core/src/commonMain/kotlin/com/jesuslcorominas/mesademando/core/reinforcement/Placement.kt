package com.jesuslcorominas.mesademando.core.reinforcement

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.conquest.Conquest
import com.jesuslcorominas.mesademando.core.conquest.TerritoryStatus
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/**
 * Where a counter may be placed, for the initial deployment and for the reinforcements. Pure queries over
 * the map and the state; the hexes come back sorted, so callers that pick one are deterministic.
 *
 * In a territory where the side may place, a land counter goes on a land hex, an air counter on an airport
 * (a city the side controls or an airport without a city) and a naval counter on a sea hex next to the
 * coast. In an invaded territory only its cities not taken count, with the land hexes of the territory
 * next to them; air counters only in those cities and naval counters only next to those of the coast. No
 * counter is placed on a hex with counters of another side.
 */
object Placement {
    /** Hexes of [territory] where [side] may place a counter of [type] in the initial deployment. */
    fun deploymentHexes(
        context: GameContext,
        state: GameState,
        territory: TerritoryId,
        type: CounterType,
        side: Side,
    ): List<HexCoord> {
        val found = context.map.territory(territory) ?: return emptyList()
        return hexesIn(context, state, found, type, side, invaded = false)
            .filterNot(occupiedByOthers(context, state, side)::contains)
    }

    /**
     * Hexes where [side] may place a reinforcement of [type] of [nation]: in the territories of the nations of
     * [side] that are not conquered, and in the enemy territories [side] has conquered whole. A nation out of
     * the war only places in its own territories (naval counters, on the sea next to them).
     */
    fun reinforcementHexes(
        context: GameContext,
        state: GameState,
        type: CounterType,
        side: Side,
        nation: NationId,
    ): List<HexCoord> {
        val homeOnly = !state.isAtWar(nation)
        val hexes = mutableSetOf<HexCoord>()
        for (territory in context.map.territories) {
            if (homeOnly && territory.nation != nation) continue
            val ownSide = state.sideOfOrNull(territory.nation) == side && side != Side.NEUTRAL
            val status = Conquest.statusOf(context, state, territory.id)
            when {
                ownSide && status == TerritoryStatus.FREE ->
                    hexes += hexesIn(context, state, territory, type, side, invaded = false)
                ownSide && status == TerritoryStatus.INVADED ->
                    hexes += hexesIn(context, state, territory, type, side, invaded = true)
                !ownSide && status == TerritoryStatus.CONQUERED && conqueredBy(context, state, territory, side) ->
                    hexes += hexesIn(context, state, territory, type, side, invaded = false)
            }
        }
        return hexes.sorted().filterNot(occupiedByOthers(context, state, side)::contains)
    }

    private fun hexesIn(
        context: GameContext,
        state: GameState,
        territory: Territory,
        type: CounterType,
        side: Side,
        invaded: Boolean,
    ): List<HexCoord> {
        val map = context.map
        val land = map.hexesOf(territory.id).filter { map.hex(it)?.terrain == Terrain.LAND }
        val held = land.filter { coord -> map.hex(coord)?.city?.let { state.controllerOf(it.id) == side } == true }
        val anchors = if (invaded) held else land
        val placeable =
            if (invaded) {
                val territoryLand = land.toSet()
                (held + held.flatMap { it.neighbors() }.filter { it in territoryLand }).distinct()
            } else {
                land
            }
        val hexes =
            when (type) {
                CounterType.LAND -> placeable
                CounterType.AIR ->
                    placeable.filter { coord ->
                        val hex = map.hex(coord) ?: return@filter false
                        hex.hasAirport && ((hex.city == null && !invaded) || coord in held)
                    }
                CounterType.NAVAL ->
                    anchors.flatMap { it.neighbors() }.filter { map.hex(it)?.terrain == Terrain.SEA }
            }
        return hexes.distinct().sorted()
    }

    /** Whether every city of [territory] is controlled by [side]. */
    private fun conqueredBy(
        context: GameContext,
        state: GameState,
        territory: Territory,
        side: Side,
    ): Boolean {
        val cities = context.map.hexesOf(territory.id).mapNotNull { context.map.hex(it)?.city }
        return cities.isNotEmpty() && cities.all { state.controllerOf(it.id) == side }
    }

    /** Hexes with a counter of a nation that is not of [side]. */
    private fun occupiedByOthers(
        context: GameContext,
        state: GameState,
        side: Side,
    ): Set<HexCoord> =
        state.counters
            .mapNotNull { (id, location) ->
                val hex = (location as? CounterLocation.OnMap)?.hex ?: return@mapNotNull null
                val nation = context.counter(id)?.nation ?: return@mapNotNull null
                hex.takeIf { state.sideOfOrNull(nation) != side }
            }.toSet()
}

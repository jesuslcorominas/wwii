package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.conquest.Conquest
import com.jesuslcorominas.mesademando.core.conquest.TerritoryStatus
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexDirections
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.victory.Victory

/** A counter of a hex as the detail panel lists it. */
data class HexCounter(
    val counter: CounterId,
    val nation: NationId,
    val side: Side?,
    val type: CounterType,
    /** Movement allowance and combat factor of its type, from the rules of the game. */
    val movement: Int,
    val combat: Int,
    val moved: Boolean,
    /** Counters it carries. */
    val aboard: Int,
)

/**
 * What the «hex detail» panel shows of [hex]: its terrain and city, the territory and how it stands, who
 * controls the city and the counters on it, from the map, the catalog and the state.
 */
data class HexDetail(
    val hex: HexCoord,
    val terrain: Terrain,
    val mountain: Boolean,
    val city: City?,
    val objective: Boolean,
    val airport: Boolean,
    val strait: Boolean,
    /** Directions (0..5, as [HexDirections]) of the sides of the hex with a river. */
    val riverSides: List<Int>,
    val territory: Territory?,
    val territoryStatus: TerritoryStatus?,
    /** Nation that holds the city now, and its side. */
    val cityOwner: NationId?,
    val cityController: Side?,
    val counters: List<HexCounter>,
) {
    companion object {
        /** The detail of [hex], or null when it is not on the map. */
        fun of(
            context: GameContext,
            state: GameState,
            hex: HexCoord,
        ): HexDetail? {
            val map = context.map
            val data = map.hex(hex) ?: return null
            val territory = map.territoryAt(hex)
            val city = data.city
            val rules = state.rules
            return HexDetail(
                hex = hex,
                terrain = data.terrain,
                mountain = data.mountain,
                city = city,
                objective = city != null && city.id in Victory.objectiveCities(context, state),
                airport = data.hasAirport,
                strait = data.strait != null,
                riverSides = (0 until HexDirections.COUNT).filter { map.hasRiver(hex, hex.neighbor(it)) },
                territory = territory,
                territoryStatus = territory?.let { Conquest.statusOf(context, state, it.id) },
                cityOwner = city?.let { state.ownerOf(it.id) },
                cityController = city?.let { state.controllerOf(it.id) },
                counters =
                    state.countersAt(hex).mapNotNull { id ->
                        val counter = context.counter(id) ?: return@mapNotNull null
                        HexCounter(
                            counter = id,
                            nation = counter.nation,
                            side = state.sideOfOrNull(counter.nation),
                            type = counter.type,
                            movement = rules.movement.factorOf(counter.type),
                            combat = rules.combat.factorOf(counter.type),
                            moved = state.movement.hasMoved(id),
                            aboard = state.countersAboard(id).size,
                        )
                    },
            )
        }
    }
}

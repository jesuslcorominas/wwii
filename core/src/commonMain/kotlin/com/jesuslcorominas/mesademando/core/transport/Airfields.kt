package com.jesuslcorominas.mesademando.core.transport

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side

/** Airports an air counter can carry land counters from and to. */
object Airfields {
    /**
     * Whether [hex] is an airport that [side] controls: the airport of a city that [side] controls, or an
     * airport without a city in a territory of a nation of [side]. An allied side's airports do not count.
     */
    fun isControlledBy(
        context: GameContext,
        state: GameState,
        hex: HexCoord,
        side: Side,
    ): Boolean {
        val found = context.map.hex(hex) ?: return false
        if (!found.hasAirport) return false
        found.city?.let { return state.controllerOf(it.id) == side }
        val owner = context.map.territoryAt(hex)?.nation ?: return false
        return state.sideOfOrNull(owner) == side
    }
}

package com.jesuslcorominas.mesademando.core.conquest

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.movement.DiplomaticBelligerence
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.ruleset.CityCaptureRule

/**
 * Which cities the active side takes when it closes its turn, following [CityCaptureRule]:
 *
 * - **Occupied**: a land counter of the active side stands in the city and its nation is an enemy of the
 *   owner (at war, on a side that is not allied: [DiplomaticBelligerence.areEnemies]). A neutral city is
 *   never taken here: entering its territory already brought it into the war through the diplomacy.
 * - **Encircled** (only [CityCaptureRule.OCCUPIED_OR_ENCIRCLED]): the city has at least one land
 *   neighbour on the board, every land neighbour holds a land counter of the active side whose nation is
 *   an enemy of the owner (sea and lakes do not count), and no counter of a nation friendly to the owner
 *   stands in the city.
 *
 * When several nations take part, the city goes to the one with most counters in the city (occupied) or
 * around it (encircled); a tie goes to the lowest nation id.
 */
internal object CityCapture {
    /** A [city] that [taker] takes from its [owner]. */
    data class Capture(
        val city: CityId,
        val owner: NationId,
        val taker: NationId,
    )

    /** Cities taken by the active side, by city id, with their owner and the nation that takes each one. */
    fun captures(
        context: GameContext,
        state: GameState,
    ): List<Capture> {
        val board = LandBoard(context, state)
        val encircles =
            when (state.rules.cityCapture) {
                CityCaptureRule.OCCUPIED_AT_END_OF_TURN -> false
                CityCaptureRule.OCCUPIED_OR_ENCIRCLED -> true
            }
        return state.cityOwners.keys
            .sortedBy { it.value }
            .mapNotNull { city ->
                val owner = state.ownerOf(city) ?: return@mapNotNull null
                val hex = context.map.cityHex(city) ?: return@mapNotNull null
                val taker =
                    board.takerIn(listOf(hex), owner)
                        ?: if (encircles) encircler(context, state, board, hex, owner) else null
                taker?.let { Capture(city, owner, it) }
            }
    }

    private fun encircler(
        context: GameContext,
        state: GameState,
        board: LandBoard,
        city: HexCoord,
        owner: NationId,
    ): NationId? {
        if (state.countersAt(city).any { counter ->
                board.nationOf(counter)?.let { Conquest.isFriendly(state, it, owner) } ==
                    true
            }
        ) {
            return null
        }
        val land =
            context.map
                .neighborsInMap(city)
                .filter { it.terrain == Terrain.LAND }
                .map { it.coord }
        if (land.isEmpty()) return null
        if (land.any { board.takerIn(listOf(it), owner) == null }) return null
        return board.takerIn(land, owner)
    }

    /** Land counters of the active side on the board, by hex, and the nations of the counters. */
    private class LandBoard(
        private val context: GameContext,
        private val state: GameState,
    ) {
        private val active: Map<HexCoord, List<NationId>> =
            state.counters.entries
                .mapNotNull { (id, location) ->
                    val counter = context.counter(id) ?: return@mapNotNull null
                    val onMap = location as? CounterLocation.OnMap ?: return@mapNotNull null
                    val side = state.sideOfOrNull(counter.nation)
                    if (counter.type != CounterType.LAND || side != state.activeSide) return@mapNotNull null
                    onMap.hex to counter.nation
                }.groupBy({ it.first }, { it.second })

        fun nationOf(counter: CounterId): NationId? = context.counter(counter)?.nation

        /**
         * The nation that takes a city of [owner] with the active land counters in [hexes] that are enemies
         * of [owner], or null if there are none: the one with most counters, ties to the lowest id.
         */
        fun takerIn(
            hexes: List<HexCoord>,
            owner: NationId,
        ): NationId? =
            hexes
                .flatMap { active[it].orEmpty() }
                .filter { DiplomaticBelligerence.areEnemies(state, it, owner) }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedWith(compareByDescending<Map.Entry<NationId, Int>> { it.value }.thenBy { it.key.value })
                .firstOrNull()
                ?.key
    }
}

package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.map.HexCoord

/** Places counters without anyone choosing where: the same state always gives the same placements. */
object AutoPlacement {
    /**
     * The placements that leave the active side of [state] with nothing to place: each counter the ruleset
     * offers it ([Ruleset.placements]), in counter id order, goes on the offered hex that holds the fewest
     * counters so far (the first of them on a tie), so the counters spread over each territory. It does not
     * close the phase. A placement the engine rejects is skipped.
     */
    fun placeActive(
        context: GameContext,
        state: GameState,
    ): List<GameAction.PlaceCounter> {
        val engine = GameEngine(context)
        val side = state.activeSide
        val occupancy = HashMap<HexCoord, Int>()
        for (location in state.counters.values) {
            val hex = (location as? CounterLocation.OnMap)?.hex ?: continue
            occupancy[hex] = (occupancy[hex] ?: 0) + 1
        }
        val placements = ArrayList<GameAction.PlaceCounter>()
        var current = state
        for ((id, hexes) in context.ruleset
            .placements(context, state)
            .entries
            .sortedBy { it.key.value }) {
            val hex = hexes.minByOrNull { occupancy[it] ?: 0 } ?: continue
            val place = GameAction.PlaceCounter(side, id, hex)
            current = (engine.apply(current, place) as? ActionResult.Applied)?.state ?: continue
            occupancy[hex] = (occupancy[hex] ?: 0) + 1
            placements += place
        }
        return placements
    }
}

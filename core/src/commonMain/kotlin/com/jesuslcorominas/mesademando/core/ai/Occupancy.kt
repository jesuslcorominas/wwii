package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith

/** Who stands where in one state, worked out in one pass over the counters. */
internal class Occupancy(
    private val context: GameContext,
    private val state: GameState,
) {
    private val byHex: Map<HexCoord, List<CounterId>> =
        state.counters.entries
            .sortedBy { it.key.value }
            .mapNotNull { (id, location) -> (location as? CounterLocation.OnMap)?.let { it.hex to id } }
            .groupBy({ it.first }, { it.second })

    /** The counters on [hex], by id. */
    fun at(hex: HexCoord): List<CounterId> = byHex[hex].orEmpty()

    /** Every occupied hex, sorted. */
    fun hexes(): List<HexCoord> = byHex.keys.sorted()

    fun sideOf(counter: CounterId): Side? = context.counter(counter)?.nation?.let(state::sideOfOrNull)

    /** How many counters of [side] or its allies stand next to [hex], [except] left out. */
    fun friendsAround(
        hex: HexCoord,
        side: Side,
        except: CounterId? = null,
    ): Int =
        hex.neighbors().sumOf { neighbor ->
            at(neighbor).count { it != except && sideOf(it)?.isAlliedWith(side) == true }
        }

    /** Whether some counter of [side] or its allies other than [except] stands on [hex]. */
    fun friendOn(
        hex: HexCoord,
        side: Side,
        except: CounterId? = null,
    ): Boolean = at(hex).any { it != except && sideOf(it)?.isAlliedWith(side) == true }
}

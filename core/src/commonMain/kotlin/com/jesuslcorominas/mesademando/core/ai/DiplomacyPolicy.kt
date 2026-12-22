package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith

/** What a nation is to the side that plays, for entering its territory and attacking its counters. */
internal enum class Stance {
    /** The side's own nations and its allies'. */
    FRIENDLY,

    /** An enemy already at war: free to enter and attack. */
    ENEMY,

    /** A neutral the side has a motive to invade. Invading it brings it into the war. */
    OPEN_NEUTRAL,

    /** Not to be entered nor attacked: a neutral without a motive, or a nation waiting for its entry. */
    CLOSED,
}

/**
 * Which nations the side may enter or attack. Everything comes from the state and the data, never from the
 * id of a nation:
 * - at war and not allied: an enemy;
 * - on the neutral side: invaded only with a motive (it holds an objective city, or it is the only way by
 *   land to an enemy territory with one) and with local superiority, more of it when the catalog says the
 *   neutral would join an enemy side;
 * - any other nation out of the war (one whose entry the rules schedule): never, so the player does not
 *   bring its entry forward.
 */
internal class DiplomacyPolicy(
    private val context: GameContext,
    private val state: GameState,
    private val side: Side,
    private val profile: AiProfile,
    private val objectives: Set<CityId>,
) {
    private val stances = HashMap<NationId, Stance>()
    private val neutralMotive = HashMap<NationId, Boolean>()

    /** Own land counters on the board, sorted by hex. */
    private val ownLandHexes: List<HexCoord> by lazy {
        state.counters.entries
            .sortedBy { it.key.value }
            .mapNotNull { (id, location) ->
                val hex = (location as? CounterLocation.OnMap)?.hex ?: return@mapNotNull null
                val counter = context.counter(id) ?: return@mapNotNull null
                if (counter.type != CounterType.LAND || state.sideOfOrNull(counter.nation) != side) null else hex
            }
    }

    /** Whether some enemy objective city is reachable by land without entering any neutral. */
    private val objectiveReachableWithoutNeutrals: Boolean by lazy { reachesEnemyObjective(open = null) }

    fun stanceOf(nation: NationId): Stance = stances.getOrPut(nation) { decide(nation) }

    /** Whether the side may end up in, pass through or attack something of [nation]. */
    fun mayAggress(nation: NationId): Boolean = stanceOf(nation).let { it == Stance.ENEMY || it == Stance.OPEN_NEUTRAL }

    /** Whether a counter of the side may enter [hex]: sea, a territory of its own side or one it may aggress. */
    fun mayEnter(hex: HexCoord): Boolean {
        val nation = context.map.territoryAt(hex)?.nation ?: return true
        return stanceOf(nation) != Stance.CLOSED
    }

    private fun decide(nation: NationId): Stance {
        val status = state.nations[nation] ?: return Stance.CLOSED
        return when {
            status.side.isAlliedWith(side) -> Stance.FRIENDLY
            status.atWar && status.side != Side.NEUTRAL -> Stance.ENEMY
            status.side == Side.NEUTRAL && hasMotive(nation) -> Stance.OPEN_NEUTRAL
            else -> Stance.CLOSED
        }
    }

    /** The neutral rule: a motive (objective or only way by land) and enough local superiority. */
    internal fun hasMotive(nation: NationId): Boolean =
        neutralMotive.getOrPut(nation) {
            val hexes = context.map.territoriesOf(nation).flatMap { context.map.hexesOf(it.id) }
            if (hexes.isEmpty()) return@getOrPut false
            val objective =
                hexes.any {
                    context.map
                        .hex(it)
                        ?.city
                        ?.id in objectives
                }
            val onlyWay = !objective && !objectiveReachableWithoutNeutrals && reachesEnemyObjective(open = nation)
            (objective || onlyWay) && superior(nation, hexes.toSet())
        }

    private fun superior(
        nation: NationId,
        territory: Set<HexCoord>,
    ): Boolean {
        val near = ownLandHexes.count { own -> territory.any { own.distanceTo(it) <= NEAR } }
        if (near == 0) return false
        val defenders =
            state.counters.count { (id, location) ->
                location is CounterLocation.OnMap && context.counter(id)?.nation == nation
            }
        val joins =
            context.catalog
                .nation(nation)
                ?.joinsWhenAttacked
                ?.get(side)
        val hostile = joins != null && !joins.isAlliedWith(side)
        val ratio = if (hostile) profile.hostileNeutralRatio else profile.neutralInvasionRatio
        return near >= ratio * defenders
    }

    /**
     * Whether the side's land counters reach by land a city in [objectives] held by an enemy at war, crossing
     * only friendly and enemy territory and, if not null, the territory of the neutral [open].
     */
    private fun reachesEnemyObjective(open: NationId?): Boolean {
        val goals =
            objectives
                .mapNotNull { city ->
                    val owner = state.ownerOf(city) ?: return@mapNotNull null
                    val status = state.nations[owner] ?: return@mapNotNull null
                    if (!status.atWar ||
                        status.side == Side.NEUTRAL ||
                        status.side.isAlliedWith(side)
                    ) {
                        return@mapNotNull null
                    }
                    context.map.cityHex(city)
                }.toSet()
        if (goals.isEmpty()) return false
        val passable = { hex: HexCoord ->
            val found = context.map.hex(hex)
            val nation = found?.territory?.let { context.map.territory(it)?.nation }
            found != null &&
                found.isLand &&
                (nation == null || nation == open || stanceWithoutNeutrals(nation))
        }
        return LandSearch.distances(ownLandHexes, passable, limit = null).keys.any { it in goals }
    }

    /** The stance of [nation] counting every neutral as closed: used to look for the only way by land. */
    private fun stanceWithoutNeutrals(nation: NationId): Boolean {
        val status = state.nations[nation] ?: return false
        return status.side.isAlliedWith(side) || (status.atWar && status.side != Side.NEUTRAL)
    }

    private companion object {
        /** Distance from the neutral's territory at which own land counters count for the superiority. */
        const val NEAR = 2
    }
}

/** Breadth-first search over land hexes. */
internal object LandSearch {
    /**
     * Steps from the nearest of [sources] to every hex reachable through hexes that pass [passable], up to
     * [limit] steps (no limit when null). Sources count even if they do not pass.
     */
    fun distances(
        sources: Collection<HexCoord>,
        passable: (HexCoord) -> Boolean,
        limit: Int?,
    ): Map<HexCoord, Int> {
        val distance = HashMap<HexCoord, Int>()
        var frontier = ArrayList<HexCoord>()
        for (source in sources.sorted()) {
            if (distance.put(source, 0) == null) frontier.add(source)
        }
        var steps = 0
        while (frontier.isNotEmpty() && (limit == null || steps < limit)) {
            steps++
            val next = ArrayList<HexCoord>()
            for (hex in frontier) {
                for (neighbor in hex.neighbors()) {
                    if (neighbor in distance || !passable(neighbor)) continue
                    distance[neighbor] = steps
                    next.add(neighbor)
                }
            }
            frontier = next
        }
        return distance
    }
}

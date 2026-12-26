package com.jesuslcorominas.mesademando.core.conquest

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith

/**
 * Control of cities and territories. Territories are conquered one by one (a homeland and each of its
 * colonies apart), and their state is never stored: it is derived from who owns each city
 * ([GameState.cityOwners]), which is all a game needs to save.
 *
 * [endOfTurn] is the only place where cities change hands. The rest are pure queries for the
 * reinforcements (#15), victory (#17), the AI and the interface.
 */
object Conquest {
    /**
     * Closes the turn of the active side: it takes the enemy cities its land counters hold (or encircle,
     * if the rules say so, see [CityCapture]), every territory that becomes conquered surrenders the land
     * counters of its nation that stand in it, and every conquered territory that got a city back is
     * liberated. Events in order: [ConquestEvent.CityCaptured] by city id; then, by territory id,
     * [ConquestEvent.TerritoryConquered] with its [ConquestEvent.CountersSurrendered], or
     * [ConquestEvent.TerritoryLiberated]; then, by nation id, [ConquestEvent.NationConquered] or
     * [ConquestEvent.NationLiberated].
     */
    fun endOfTurn(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied {
        val captures = CityCapture.captures(context, state)
        if (captures.isEmpty()) return ActionResult.Applied(state)

        val territories = TerritoryCities.of(context)
        val before = territories.keys.associateWith { statusOf(context, state, it, territories) }
        var next = state
        val events = mutableListOf<GameEvent>()
        for ((city, owner, taker) in captures) {
            val newOwner = newOwner(context, state, city, taker)
            events += ConquestEvent.CityCaptured(city, owner, newOwner)
            next = next.withCityOwner(city, newOwner)
        }

        val changed = mutableSetOf<NationId>()
        for ((territory, nation) in context.map.territories
            .map { it.id to it.nation }
            .sortedBy { it.first.value }) {
            val was = before.getValue(territory)
            val now = statusOf(context, next, territory, territories)
            if (now == TerritoryStatus.CONQUERED && was != TerritoryStatus.CONQUERED) {
                events += ConquestEvent.TerritoryConquered(territory, nation)
                val surrendered = surrendering(context, next, territory, nation)
                if (surrendered.isNotEmpty()) events += ConquestEvent.CountersSurrendered(territory, surrendered)
                surrendered.forEach { next = next.withCounter(it, CounterLocation.Eliminated) }
                changed += nation
            } else if (was == TerritoryStatus.CONQUERED && now != TerritoryStatus.CONQUERED) {
                events += ConquestEvent.TerritoryLiberated(territory, nation)
                changed += nation
            }
        }
        for (nation in changed.sortedBy { it.value }) {
            val was = isConquered(context, state, nation, territories)
            val now = isConquered(context, next, nation, territories)
            if (now && !was) events += ConquestEvent.NationConquered(nation)
            if (was && !now) events += ConquestEvent.NationLiberated(nation)
        }
        return ActionResult.Applied(next, events)
    }

    /**
     * State of [territory]: [TerritoryStatus.CONQUERED] when it has cities and none is held by a nation
     * friendly to its own (itself, its side or an allied side), [TerritoryStatus.INVADED] when only some
     * are, and [TerritoryStatus.FREE] otherwise. A territory without cities is always free: nothing in it
     * can be taken.
     */
    fun statusOf(
        context: GameContext,
        state: GameState,
        territory: TerritoryId,
    ): TerritoryStatus = statusOf(context, state, territory, TerritoryCities.of(context))

    /**
     * Whether every territory of [nation] on the map is conquered. A nation without territories that can
     * be conquered (none on the map, as the United States, or none with cities) is never conquered.
     */
    fun isConquered(
        context: GameContext,
        state: GameState,
        nation: NationId,
    ): Boolean = isConquered(context, state, nation, TerritoryCities.of(context))

    /**
     * Cities controlled by each side now, through the nation that owns them. One pass over
     * [GameState.cityOwners]; sides without cities are left out.
     */
    fun citiesBySide(state: GameState): Map<Side, Set<CityId>> {
        val bySide = mutableMapOf<Side, MutableSet<CityId>>()
        for ((city, owner) in state.cityOwners) {
            val side = state.sideOfOrNull(owner) ?: continue
            bySide.getOrPut(side) { mutableSetOf() } += city
        }
        return bySide
    }

    /** How many of [cities] (all of them if null) [side] controls now. */
    fun cityCount(
        state: GameState,
        side: Side,
        cities: Collection<CityId>? = null,
    ): Int = (cities ?: state.cityOwners.keys).count { state.controllerOf(it) == side }

    /**
     * Whether a city owned by [holder] counts as held by the territory of [nation]: the same nation, or a
     * nation of the same or an allied side. Neutrals only count as friendly to themselves.
     */
    internal fun isFriendly(
        state: GameState,
        holder: NationId,
        nation: NationId,
    ): Boolean {
        if (holder == nation) return true
        val holding = state.sideOfOrNull(holder) ?: return false
        val owning = state.sideOfOrNull(nation) ?: return false
        return holding.isAlliedWith(owning)
    }

    private fun isConquered(
        context: GameContext,
        state: GameState,
        nation: NationId,
        territories: Map<TerritoryId, List<CityId>>,
    ): Boolean {
        val own = context.map.territoriesOf(nation).filter { territories[it.id].orEmpty().isNotEmpty() }
        return own.isNotEmpty() && own.all { statusOf(context, state, it.id, territories) == TerritoryStatus.CONQUERED }
    }

    private fun statusOf(
        context: GameContext,
        state: GameState,
        territory: TerritoryId,
        territories: Map<TerritoryId, List<CityId>>,
    ): TerritoryStatus {
        val cities = territories[territory].orEmpty()
        val nation = context.map.territory(territory)?.nation ?: return TerritoryStatus.FREE
        val friendly = cities.count { city -> state.ownerOf(city)?.let { isFriendly(state, it, nation) } == true }
        return when {
            cities.isEmpty() || friendly == cities.size -> TerritoryStatus.FREE
            friendly == 0 -> TerritoryStatus.CONQUERED
            else -> TerritoryStatus.INVADED
        }
    }

    /**
     * Who owns [city] once [taker] takes it: the nation of its territory if [taker] is friendly to it (a
     * liberation), or [taker] if it is an enemy.
     */
    private fun newOwner(
        context: GameContext,
        state: GameState,
        city: CityId,
        taker: NationId,
    ): NationId {
        val home =
            context.map
                .cityHex(city)
                ?.let(context.map::territoryAt)
                ?.nation ?: return taker
        return if (isFriendly(state, taker, home)) home else taker
    }

    /** Land counters of [nation] on the hexes of [territory], by id. */
    private fun surrendering(
        context: GameContext,
        state: GameState,
        territory: TerritoryId,
        nation: NationId,
    ): List<CounterId> {
        val hexes: Set<HexCoord> = context.map.hexesOf(territory).toSet()
        return state.counters
            .filter { (id, location) ->
                location is CounterLocation.OnMap &&
                    location.hex in hexes &&
                    context.counter(id)?.let { it.nation == nation && it.type == CounterType.LAND } == true
            }.keys
            .sortedBy { it.value }
    }
}

/** Cities of each territory of the map, by id. */
internal object TerritoryCities {
    fun of(context: GameContext): Map<TerritoryId, List<CityId>> = of(context.map)

    fun of(map: HexMap): Map<TerritoryId, List<CityId>> {
        val byTerritory = map.territories.associate { it.id to mutableListOf<CityId>() }
        for (hex in map.hexes) {
            val city = hex.city ?: continue
            val territory: Territory = map.territoryAt(hex.coord) ?: continue
            byTerritory.getValue(territory.id) += city.id
        }
        return byTerritory.mapValues { (_, cities) -> cities.sortedBy { it.value } }
    }
}

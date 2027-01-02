package com.jesuslcorominas.mesademando.core.reinforcement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.conquest.Conquest
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.SpecialCondition
import com.jesuslcorominas.mesademando.core.setup.SpecialEffect

/**
 * The initial deployment and the reinforcements: [place] applies a [GameAction.PlaceCounter], and the
 * ruleset calls [closeDeployment] and [closeReinforcements] when the active side ends those phases.
 *
 * - **Deployment** (turn 0): each side places the counters waiting in their territory
 *   ([CounterLocation.PendingDeployment]) on a hex of [Placement.deploymentHexes]. The phase does not close
 *   while one of them still has a legal hex; those without one are lost. When the last side closes it, the
 *   counters of the neutrals are placed by the engine, the same way every game.
 * - **Reinforcements** (turns 1 and on): the side places the counters [available] to it on a hex of
 *   [Placement.reinforcementHexes]. When the phase closes, the ones it did not place are lost, as are the
 *   ones due this turn to a nation that is conquered (a liberated nation gets the ones of later turns), and
 *   the [SpecialEffect.JoinSide] specials of the side whose condition holds bring their nation in.
 *
 * Lost counters are [CounterLocation.Eliminated], as every counter out of the game.
 */
object Reinforcements {
    fun place(
        context: GameContext,
        state: GameState,
        action: GameAction.PlaceCounter,
        deploymentPhase: PhaseId,
        reinforcementPhase: PhaseId,
    ): ActionResult {
        val counter = action.counter
        val legal =
            when (val found = legalHexes(context, state, counter, action.side, deploymentPhase, reinforcementPhase)) {
                is LegalHexes.Refused -> return reject(found.reason)
                is LegalHexes.Found -> found.hexes
            }
        if (action.hex !in legal) return reject(ReinforcementRejection.IllegalHex(counter, action.hex))
        return ActionResult.Applied(
            state.withCounter(counter, CounterLocation.OnMap(action.hex)),
            listOf(ReinforcementEvent.CounterPlaced(counter, action.hex)),
        )
    }

    /**
     * What the active side may place now, by counter id, with the hexes where [place] accepts each one: its
     * pending counters in the deployment, the reinforcements [available] to it in the reinforcement phase.
     * Counters with no legal hex are left out; outside those phases it is empty. The same check as [place],
     * so every pair offered is accepted and every hex left out is rejected.
     */
    fun options(
        context: GameContext,
        state: GameState,
        deploymentPhase: PhaseId,
        reinforcementPhase: PhaseId,
    ): Map<CounterId, List<HexCoord>> {
        val side = state.activeSide
        val candidates =
            when (state.phase) {
                deploymentPhase -> pendingOf(context, state) { it == side }.map { it.first }
                reinforcementPhase -> available(context, state).sortedBy { it.value }
                else -> return emptyMap()
            }
        // The hexes depend only on the territory (in the deployment), the nation and the type: worked out once
        // for each.
        val cache = HashMap<Triple<CounterLocation?, NationId, CounterType>, List<HexCoord>>()
        val options = LinkedHashMap<CounterId, List<HexCoord>>()
        for (counter in candidates) {
            val found = context.counter(counter) ?: continue
            val type = found.type
            val key = Triple(state.locationOf(counter) as? CounterLocation.PendingDeployment, found.nation, type)
            val hexes =
                cache.getOrPut(key) {
                    when (val found = legalHexes(context, state, counter, side, deploymentPhase, reinforcementPhase)) {
                        is LegalHexes.Refused -> emptyList()
                        is LegalHexes.Found -> found.hexes
                    }
                }
            if (hexes.isNotEmpty()) options[counter] = hexes
        }
        return options
    }

    /** The hexes where [side] may place [counter] now, or why it cannot place it at all. */
    private fun legalHexes(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        side: Side,
        deploymentPhase: PhaseId,
        reinforcementPhase: PhaseId,
    ): LegalHexes {
        val found = context.counter(counter) ?: return LegalHexes.Refused(ReinforcementRejection.NotPlaceable(counter))
        val type = found.type
        return when (state.phase) {
            deploymentPhase -> {
                val pending =
                    state.locationOf(counter) as? CounterLocation.PendingDeployment
                        ?: return LegalHexes.Refused(ReinforcementRejection.NotPlaceable(counter))
                LegalHexes.Found(Placement.deploymentHexes(context, state, pending.territory, type, side))
            }
            reinforcementPhase -> {
                if (counter !in available(context, state)) {
                    return LegalHexes.Refused(ReinforcementRejection.NotPlaceable(counter))
                }
                LegalHexes.Found(Placement.reinforcementHexes(context, state, type, side, found.nation))
            }
            else -> LegalHexes.Refused(ReinforcementRejection.NotPlacementPhase(state.phase))
        }
    }

    private sealed interface LegalHexes {
        data class Found(
            val hexes: List<HexCoord>,
        ) : LegalHexes

        data class Refused(
            val reason: ReinforcementRejection,
        ) : LegalHexes
    }

    /**
     * Reinforcements the active side may place now, by id: counters of the reserve of nations of its side
     * that arrive this turn, or whose key city bonus holds now. A conquered nation receives nothing. Turns past
     * the last one of the setup (when the game goes on) have no reinforcements.
     */
    fun available(
        context: GameContext,
        state: GameState,
    ): List<CounterId> = notConquered(context, state, dueNow(context, state))

    /** The counters of [due] whose nation is not conquered in [state]. */
    private fun notConquered(
        context: GameContext,
        state: GameState,
        due: List<CounterId>,
    ): List<CounterId> {
        val conquered = mutableMapOf<NationId, Boolean>()
        return due.filter { id ->
            val nation = context.counter(id)?.nation ?: return@filter false
            !conquered.getOrPut(nation) { Conquest.isConquered(context, state, nation) }
        }
    }

    /**
     * Counters of the reserve of nations of the active side that would arrive now, conquered or not: by turn,
     * the ones of this turn; by condition, the ones whose condition holds. Empty outside the setup's turns.
     */
    private fun dueNow(
        context: GameContext,
        state: GameState,
    ): List<CounterId> {
        if (state.turn < context.setup.firstTurn || state.turn > context.setup.lastTurn) return emptyList()
        val schedule = context.reinforcementSchedule
        return state
            .countersIn(CounterLocation.Reserve)
            .filter { id ->
                val nation = context.counter(id)?.nation ?: return@filter false
                if (state.sideOfOrNull(nation) != state.activeSide) return@filter false
                when (val arrival = schedule.arrivalOf(id)) {
                    is Arrival.OnTurn -> arrival.turn == state.turn
                    is Arrival.OnCondition -> holds(state, arrival.condition)
                    null -> false
                }
            }
    }

    /**
     * Closes the deployment of the active side: rejected while one of its pending counters has a legal hex;
     * the ones without any are lost. After the last side of the order, the neutrals are placed.
     */
    fun closeDeployment(
        context: GameContext,
        state: GameState,
    ): ActionResult {
        val side = state.activeSide
        val pending = pendingOf(context, state) { it == side }
        val (placeable, stuck) =
            pending.partition { (id, territory) ->
                Placement.deploymentHexes(context, state, territory, typeOf(context, id), side).isNotEmpty()
            }
        if (placeable.isNotEmpty()) {
            return reject(ReinforcementRejection.DeploymentNotFinished(placeable.map { it.first }))
        }
        var next = state
        val events = mutableListOf<GameEvent>()
        if (stuck.isNotEmpty()) {
            val lost = stuck.map { it.first }
            lost.forEach { next = next.withCounter(it, CounterLocation.Eliminated) }
            events += ReinforcementEvent.ReinforcementsLost(lost)
        }
        if (state.turnOrder.last() == side) {
            val neutrals = deployNeutrals(context, next)
            next = neutrals.state
            events += neutrals.events
        }
        return ActionResult.Applied(next, events)
    }

    /**
     * Closes the reinforcement phase of the active side: the reinforcements it did not place are lost, and so
     * are the ones due by turn to its conquered nations (in the same [ReinforcementEvent.ReinforcementsLost]), and
     * every active [SpecialEffect.JoinSide] of its side whose condition holds brings its nation, if it is
     * still neutral, into the war on that side.
     */
    fun closeReinforcements(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied {
        var next = state
        val events = mutableListOf<GameEvent>()
        // Unplaced ones, and the ones due by turn to a conquered nation: their turn will not come back. Bonuses
        // by condition of a conquered nation wait, since the condition may hold again once it is liberated.
        val due = dueNow(context, state)
        val available = notConquered(context, state, due).toSet()
        val schedule = context.reinforcementSchedule
        val lost = due.filter { it in available || schedule.arrivalOf(it) is Arrival.OnTurn }
        if (lost.isNotEmpty()) {
            lost.forEach { next = next.withCounter(it, CounterLocation.Eliminated) }
            events += ReinforcementEvent.ReinforcementsLost(lost)
        }
        for (special in context.ruleset.config.specials
            .activeSpecials(context.setup)) {
            val join = special.effect as? SpecialEffect.JoinSide ?: continue
            if (join.side != state.activeSide || !holds(next, join.condition)) continue
            if (next.sideOfOrNull(join.nation) != Side.NEUTRAL) continue
            next = next.withNation(join.nation, NationStatus(join.side, atWar = true))
            events += ReinforcementEvent.NationJoinedSide(join.nation, join.side, special.id)
        }
        return ActionResult.Applied(next, events)
    }

    /**
     * Places every pending counter of the neutral nations, by id: land counters spread over the cities of
     * their territory in city id order (over its land hexes if it has none), air counters over its airports
     * and naval counters over the sea hexes of its coast. A counter with no legal hex is lost.
     */
    private fun deployNeutrals(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied {
        var next = state
        val events = mutableListOf<GameEvent>()
        val lost = mutableListOf<CounterId>()
        val used = mutableMapOf<Pair<TerritoryId, CounterType>, Int>()
        for ((id, territory) in pendingOf(context, state) { it == Side.NEUTRAL }) {
            val type = typeOf(context, id)
            val hexes = neutralHexes(context, next, territory, type)
            if (hexes.isEmpty()) {
                lost += id
                next = next.withCounter(id, CounterLocation.Eliminated)
                continue
            }
            val index = used.getOrElse(territory to type) { 0 }
            used[territory to type] = index + 1
            val hex = hexes[index % hexes.size]
            next = next.withCounter(id, CounterLocation.OnMap(hex))
            events += ReinforcementEvent.CounterPlaced(id, hex)
        }
        if (lost.isNotEmpty()) events += ReinforcementEvent.ReinforcementsLost(lost)
        return ActionResult.Applied(next, events)
    }

    private fun neutralHexes(
        context: GameContext,
        state: GameState,
        territory: TerritoryId,
        type: CounterType,
    ): List<HexCoord> {
        val hexes = Placement.deploymentHexes(context, state, territory, type, Side.NEUTRAL)
        if (type != CounterType.LAND) return hexes
        val cities =
            hexes.mapNotNull { coord ->
                context.map
                    .hex(coord)
                    ?.city
                    ?.let { it.id.value to coord }
            }
        return if (cities.isEmpty()) hexes else cities.sortedBy { it.first }.map { it.second }
    }

    /** Pending counters of the deployment whose nation's side passes [sideFilter], by id, with their territory. */
    private fun pendingOf(
        context: GameContext,
        state: GameState,
        sideFilter: (Side) -> Boolean,
    ): List<Pair<CounterId, TerritoryId>> =
        state.counters
            .mapNotNull { (id, location) ->
                val pending = location as? CounterLocation.PendingDeployment ?: return@mapNotNull null
                val nation = context.counter(id)?.nation ?: return@mapNotNull null
                val side = state.sideOfOrNull(nation) ?: return@mapNotNull null
                if (sideFilter(side)) id to pending.territory else null
            }.sortedBy { it.first.value }

    private fun typeOf(
        context: GameContext,
        id: CounterId,
    ): CounterType = context.counter(id)!!.type

    private fun holds(
        state: GameState,
        condition: SpecialCondition,
    ): Boolean =
        when (condition) {
            is SpecialCondition.ControlsCity -> state.controllerOf(CityId(condition.cityId)) == condition.side
        }

    private fun reject(reason: ReinforcementRejection) = ActionResult.Rejected(reason)
}

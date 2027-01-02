package com.jesuslcorominas.mesademando.core.reinforcement

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.ruleset.SpecialSelection
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.SpecialCondition
import com.jesuslcorominas.mesademando.core.setup.SpecialEffect

/** When a counter of the reserve enters the game. */
sealed interface Arrival {
    /** In the reinforcement phase of campaign [turn]. */
    data class OnTurn(
        val turn: Int,
    ) : Arrival

    /** In the first reinforcement phase of its side in which [condition] holds (a key city bonus). */
    data class OnCondition(
        val condition: SpecialCondition,
    ) : Arrival
}

/**
 * The arrival of every counter that does not start in the initial deployment, derived from the setup and
 * the specials in play, never stored. For each nation and counter type, the counters are taken in catalog
 * order, the same order the initial state gives them: first the ones of the initial deployment (they only
 * arrive later if their nation is deferred), then the base table turn by turn, then the key city bonuses in
 * setup order. Counters left over never arrive: they stay in the reserve.
 *
 * Because each bonus owns its counters, a bonus has been collected once its counters have left the reserve:
 * the state needs nothing else to remember it.
 */
class ReinforcementSchedule private constructor(
    private val arrivals: Map<CounterId, Arrival>,
) {
    /** When [counter] arrives, or null if it starts in the deployment or never arrives. */
    fun arrivalOf(counter: CounterId): Arrival? = arrivals[counter]

    companion object {
        /**
         * The turn the deployment of [nation] is deferred to by an active special, or null if it deploys at the
         * start.
         */
        fun deferredTurnOf(
            specials: SpecialSelection,
            setup: GameSetup,
            nation: NationId,
        ): Int? =
            specials
                .activeSpecials(setup)
                .asSequence()
                .mapNotNull { it.effect as? SpecialEffect.DeferredEntry }
                .flatMap { it.nations }
                .firstOrNull { it.nation == nation }
                ?.turn

        fun of(
            catalog: NationCatalog,
            setup: GameSetup,
            specials: SpecialSelection,
        ): ReinforcementSchedule {
            val bonuses =
                specials
                    .activeSpecials(setup)
                    .mapNotNull { it.effect as? SpecialEffect.KeyCityBonus }
                    .flatMap { it.bonuses }
            val arrivals = mutableMapOf<CounterId, Arrival>()
            for (nation in catalog.nations) {
                val deferred = deferredTurnOf(specials, setup, nation.id)
                val deployed = setup.deployedCountOf(nation.id)
                for (type in CounterType.entries) {
                    val pool = catalog.countersOf(nation.id).filter { it.type == type }.iterator()
                    repeat(deployed[type]) {
                        val counter = pool.next().id
                        if (deferred != null) arrivals[counter] = Arrival.OnTurn(deferred)
                    }
                    for (reinforcement in setup.reinforcementsOf(nation.id).sortedBy { it.turn }) {
                        repeat(reinforcement.counts[type]) {
                            arrivals[pool.next().id] =
                                Arrival.OnTurn(reinforcement.turn)
                        }
                    }
                    for (bonus in bonuses.filter { it.nation == nation.id }) {
                        repeat(bonus.counts[type]) { arrivals[pool.next().id] = Arrival.OnCondition(bonus.condition) }
                    }
                }
            }
            return ReinforcementSchedule(arrivals)
        }
    }
}

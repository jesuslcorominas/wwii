package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.reinforcement.Placement
import com.jesuslcorominas.mesademando.core.reinforcement.Reinforcements

/**
 * Places the initial deployment and the reinforcements of the playing side: every counter that can be
 * placed is placed, on the legal hex that scores best (threatened own cities first, then the front and the
 * way to the cities the side wants). Land counters go first, so they take the cities.
 */
internal class PlacementPlanner(
    private val assessment: Assessment,
    private val random: AiRandom,
) {
    private val context = assessment.context
    private val side = assessment.side
    private val score = HexScore(assessment)

    fun deploy(runner: PhaseRunner) {
        for (counter in pendingDeployment(runner)) {
            val location = runner.state.locationOf(counter) as? CounterLocation.PendingDeployment ?: continue
            val type = context.counter(counter)?.type ?: continue
            val hexes = Placement.deploymentHexes(context, runner.state, location.territory, type, side)
            place(runner, counter, type, hexes)
        }
    }

    fun reinforce(runner: PhaseRunner) {
        // One list of hexes per type for the nations at war, and one per nation and type for each nation out of
        // the war, which places only at home. A land hex taken leaves every list, also those made later.
        val hexesByKind = HashMap<Pair<NationId?, CounterType>, MutableList<HexCoord>>()
        val taken = HashSet<HexCoord>()
        for (counter in Reinforcements.available(context, runner.state).sortedWith(byType())) {
            val found = context.counter(counter) ?: continue
            val type = found.type
            val ownList = found.nation.takeUnless { runner.state.isAtWar(it) }
            val hexes =
                hexesByKind.getOrPut(ownList to type) {
                    Placement
                        .reinforcementHexes(context, runner.state, type, side, found.nation)
                        .filterNot { type == CounterType.LAND && it in taken }
                        .toMutableList()
                }
            val placed = place(runner, counter, type, hexes) ?: continue
            if (type == CounterType.LAND) {
                taken += placed
                hexesByKind.filterKeys { it.second == CounterType.LAND }.values.forEach { it.remove(placed) }
            }
        }
    }

    /** Places each pending counter of the side on its first legal hex: the remedy when closing fails. */
    fun deployAnywhere(runner: PhaseRunner) {
        for (counter in pendingDeployment(runner)) {
            val location = runner.state.locationOf(counter) as? CounterLocation.PendingDeployment ?: continue
            val type = context.counter(counter)?.type ?: continue
            Placement
                .deploymentHexes(context, runner.state, location.territory, type, side)
                .firstOrNull { runner.tryApply(GameAction.PlaceCounter(side, counter, it), force = true) }
        }
    }

    /** Tries the best hexes for [counter] in order; the hex where it went, or null. */
    private fun place(
        runner: PhaseRunner,
        counter: CounterId,
        type: CounterType,
        hexes: List<HexCoord>,
    ): HexCoord? {
        if (hexes.isEmpty()) return null
        val occupancy = Occupancy(context, runner.state)
        val ranked =
            hexes
                .map { it to score.of(type, it, occupancy, self = null) }
                .sortedWith(compareByDescending<Pair<HexCoord, Double>> { it.second }.thenBy { it.first })
                .map { it.first }
        for (hex in random.blunder(ranked, assessment.profile.blunderPermille).take(ATTEMPTS)) {
            if (runner.tryApply(GameAction.PlaceCounter(side, counter, hex))) return hex
        }
        return null
    }

    private fun pendingDeployment(runner: PhaseRunner): List<CounterId> =
        runner.state.counters.entries
            .filter { (id, location) ->
                location is CounterLocation.PendingDeployment &&
                    context.counter(id)?.nation?.let(runner.state::sideOfOrNull) == side
            }.map { it.key }
            .sortedWith(byType())

    private fun byType(): Comparator<CounterId> =
        compareBy<CounterId> { context.counter(it)?.type?.ordinal ?: Int.MAX_VALUE }.thenBy { it.value }

    private companion object {
        const val ATTEMPTS = 6
    }
}

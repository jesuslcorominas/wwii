package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.combat.CombatRejection
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord

/**
 * The combat phase of the playing side: first every attack a zone of control obliges, then, one at a time,
 * the attack with the best expected value among those whose chance of winning reaches the profile's
 * threshold, preferring hexes with cities. After each won combat it advances into an emptied hex when that
 * takes a city or brings the counter closer to the cities the side wants.
 */
internal class CombatPlanner(
    private val assessment: Assessment,
    private val random: AiRandom,
) {
    private val context = assessment.context
    private val side = assessment.side
    private val profile = assessment.profile

    fun play(runner: PhaseRunner) {
        fulfilObligations(runner)
        val skipped = HashSet<HexCoord>()
        while (!runner.exhausted && !runner.state.isOver) {
            val options =
                attackOptions(runner.state, skipped)
                    .filter { it.odds >= profile.minAttackOdds && it.value > 0.0 }
                    .sortedWith(OPTION_ORDER)
            val chosen = random.blunder(options, profile.blunderPermille).firstOrNull() ?: break
            if (runner.tryApply(chosen.action)) {
                advance(runner)
            } else {
                skipped += chosen.action.targets
            }
        }
    }

    /** Makes every attack a zone of control obliges, the best one for each counter whatever its odds. */
    fun fulfilObligations(runner: PhaseRunner) {
        val failed = HashSet<CounterId>()
        while (!runner.state.isOver) {
            val pending = Combat.closePhase(context, runner.state) as? CombatRejection.UnfulfilledObligation ?: return
            if (pending.counter in failed) return
            val best = obligedOptions(runner.state, pending.counter, pending.targets).maxWithOrNull(VALUE_ORDER)
            if (best == null || !runner.tryApply(best.action, force = true)) {
                failed += pending.counter
                continue
            }
            advance(runner)
        }
    }

    private fun obligedOptions(
        state: GameState,
        counter: CounterId,
        targets: List<HexCoord>,
    ): List<AttackOption> {
        val occupancy = Occupancy(context, state)
        val sorted = targets.sorted()
        // All the targets, the largest group the counter may attack (which meets the obligation when not all
        // of them can be attacked together) and each one alone; the preview keeps the legal ones.
        val largest = Combat.largestObligedGroup(context, state, counter, sorted)
        val groups =
            (listOf(sorted, largest) + if (sorted.size > 1) sorted.map { listOf(it) } else emptyList())
                .filter { it.isNotEmpty() }
                .distinct()
        return groups.flatMap { group ->
            val helpers = attackersNextTo(state, occupancy, group).filter { it != counter }
            val sets = listOf(listOf(counter) + helpers, listOf(counter)) + helpers.map { listOf(counter, it) }
            sets.distinct().take(profile.budget.maxAttackSets).mapNotNull { preview(state, group, it) }
        }
    }

    private fun attackOptions(
        state: GameState,
        skipped: Set<HexCoord>,
    ): List<AttackOption> {
        val occupancy = Occupancy(context, state)
        val options = ArrayList<AttackOption>()
        for (hex in occupancy.hexes()) {
            if (hex in skipped || !isTarget(state, occupancy, hex)) continue
            val pool = attackersNextTo(state, occupancy, listOf(hex))
            if (pool.isEmpty()) continue
            val best = attackerSets(pool).mapNotNull { preview(state, listOf(hex), it) }.maxWithOrNull(VALUE_ORDER)
            if (best != null) options += best
        }
        return options
    }

    /** Whether every counter on [hex] is one the side may attack and none has fought yet. */
    private fun isTarget(
        state: GameState,
        occupancy: Occupancy,
        hex: HexCoord,
    ): Boolean {
        val defenders = occupancy.at(hex)
        return defenders.isNotEmpty() &&
            defenders.all { id ->
                val nation = context.counter(id)?.nation ?: return@all false
                assessment.policy.mayAggress(nation) && !state.combat.hasFought(id)
            }
    }

    /** Counters of the side next to some hex of [targets] that may still fight, by id. */
    private fun attackersNextTo(
        state: GameState,
        occupancy: Occupancy,
        targets: List<HexCoord>,
    ): List<CounterId> =
        targets
            .flatMap { it.neighbors() }
            .distinct()
            .flatMap(occupancy::at)
            .distinct()
            .filter { id ->
                val nation = context.counter(id)?.nation ?: return@filter false
                state.sideOfOrNull(nation) == side && state.isAtWar(nation) && !state.combat.hasFought(id)
            }.sortedBy { it.value }

    /**
     * Groups to try from [pool]: all of them, each type alone, then pairs, single counters and triples, up
     * to the budget. The preview says which ones the rules allow.
     */
    private fun attackerSets(pool: List<CounterId>): List<List<CounterId>> {
        val sets = LinkedHashSet<List<CounterId>>()
        sets += pool
        for (type in CounterType.entries) {
            val ofType = pool.filter { context.counter(it)?.type == type }
            if (ofType.isNotEmpty()) sets += ofType
        }
        for (i in pool.indices) for (j in i + 1 until pool.size) sets += listOf(pool[i], pool[j])
        for (counter in pool) sets += listOf(counter)
        for (i in pool.indices) {
            for (j in i + 1 until pool.size) for (k in j + 1 until pool.size) sets += listOf(pool[i], pool[j], pool[k])
        }
        return sets.take(profile.budget.maxAttackSets)
    }

    private fun preview(
        state: GameState,
        targets: List<HexCoord>,
        attackers: List<CounterId>,
    ): AttackOption? {
        val action = GameAction.DeclareCombat(side, targets, attackers)
        val legal = Combat.preview(context, state, action) as? CombatPreview.Legal ?: return null
        val odds = legal.odds
        val cities = targets.sumOf { hex -> assessment.cityAt(hex)?.let(assessment::cityValue) ?: 0.0 }
        val value =
            odds.expectedDefenderLosses - profile.lossAversion * odds.expectedAttackerLosses +
                odds.attackerWins * profile.cityAttackBonus * cities
        return AttackOption(action, odds.attackerWins, value)
    }

    /** Advances into each emptied hex worth it, with the first surviving counter that can. */
    private fun advance(runner: PhaseRunner) {
        val pending = runner.state.combat.pendingAdvance ?: return
        for (hex in pending.hexes.sorted()) {
            if (!worthAdvancing(runner.state, hex)) continue
            for (counter in pending.counters) {
                val open = runner.state.combat.pendingAdvance ?: return
                if (hex !in open.hexes || counter !in open.counters) continue
                if (runner.tryApply(GameAction.AdvanceAfterCombat(side, counter, hex))) break
            }
        }
    }

    private fun worthAdvancing(
        state: GameState,
        hex: HexCoord,
    ): Boolean {
        val city = assessment.cityAt(hex)
        if (city != null && !assessment.holds(city)) return true
        val from =
            state.combat.pendingAdvance
                ?.counters
                ?.mapNotNull { (state.locationOf(it) as? CounterLocation.OnMap)?.hex }
                ?.maxOfOrNull(assessment::advanceValue) ?: return false
        return assessment.advanceValue(hex) > from && assessment.threatAt(hex) <= ADVANCE_THREAT
    }

    private data class AttackOption(
        val action: GameAction.DeclareCombat,
        val odds: Double,
        val value: Double,
    )

    private companion object {
        /** Enemy counters that may strike a hex at most, for advancing into it without a city. */
        const val ADVANCE_THREAT = 3

        /** Best value first; then fewer attackers, then the targets and attackers by order, for a stable choice. */
        val VALUE_ORDER: Comparator<AttackOption> =
            compareBy<AttackOption> { it.value }
                .thenByDescending { it.action.attackers.size }
                .thenByDescending { it.action.targets.first() }
                .thenByDescending { it.action.attackers.joinToString { id -> id.value } }

        val OPTION_ORDER: Comparator<AttackOption> = VALUE_ORDER.reversed()
    }
}

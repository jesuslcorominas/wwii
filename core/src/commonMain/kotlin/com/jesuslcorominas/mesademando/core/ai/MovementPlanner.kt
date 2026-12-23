package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Reach
import com.jesuslcorominas.mesademando.core.movement.countsAsEntry
import com.jesuslcorominas.mesademando.core.transport.Transport

/**
 * The movement phase of the playing side, in this order:
 * 1. cargo already aboard gets off where the coast leads somewhere;
 * 2. attack plans: for the enemy hexes worth most, land counters gather around one while the attack that
 *    would follow does not reach the profile's chance of winning; the moves are kept only if it does;
 * 3. land counters, nearest to the cities the side wants first, go to the hex that scores best, if it is
 *    better than staying; into an enemy zone of control only when the attack that must follow is good
 *    enough;
 * 4. land counters with no way by land to any wanted city (islands, cut-off colonies) go aboard a naval
 *    counter next to them; loaded naval counters sail to a coast with a way to those cities and unload;
 *    empty ones sail towards the counters waiting for them;
 * 5. air counters go where they guard threatened cities or back the front.
 * No move enters the territory of a nation the policy closes.
 */
internal class MovementPlanner(
    private val assessment: Assessment,
    private val random: AiRandom,
) {
    private val context = assessment.context
    private val side = assessment.side
    private val profile = assessment.profile
    private val score = HexScore(assessment)

    fun play(runner: PhaseRunner) {
        unload(runner)
        planAttacks(runner)
        for (counter in ownCounters(runner.state, CounterType.LAND).sortedWith(frontFirst(runner.state))) {
            if (runner.exhausted) return
            moveOne(runner, counter, CounterType.LAND)
        }
        embarkStranded(runner)
        sailLoaded(runner)
        sailToStranded(runner)
        for (counter in ownCounters(runner.state, CounterType.AIR)) {
            if (runner.exhausted) return
            moveOne(runner, counter, CounterType.AIR)
        }
    }

    /** Own counters of [type] on the board that have not moved, by id. */
    private fun ownCounters(
        state: GameState,
        type: CounterType,
    ): List<CounterId> =
        state.counters.entries
            .filter { (id, location) ->
                val counter = context.counter(id)
                location is CounterLocation.OnMap &&
                    counter?.type == type &&
                    state.sideOfOrNull(counter.nation) == side &&
                    !state.movement.hasMoved(id)
            }.map { it.key }
            .sortedBy { it.value }

    private fun hexOf(
        state: GameState,
        counter: CounterId,
    ): HexCoord? = (state.locationOf(counter) as? CounterLocation.OnMap)?.hex

    private fun frontFirst(state: GameState): Comparator<CounterId> =
        compareByDescending<CounterId> { id -> hexOf(state, id)?.let(assessment::advanceValue) ?: 0.0 }
            .thenBy { it.value }

    private fun moveOne(
        runner: PhaseRunner,
        counter: CounterId,
        type: CounterType,
    ) {
        val state = runner.state
        val from = hexOf(state, counter) ?: return
        val reach = Transport.reachable(context, state, counter) ?: return
        val occupancy = Occupancy(context, state)
        val stay = score.of(type, from, occupancy, counter)
        val ranked =
            reach.destinations.keys
                .map { it to score.of(type, it, occupancy, counter) }
                .filter { it.second > stay + MIN_GAIN }
                .sortedWith(compareByDescending<Pair<HexCoord, Double>> { it.second }.thenBy { it.first })
                .map { it.first }
        var zoneChecks = profile.budget.maxZoneChecks
        for (hex in random.blunder(ranked, profile.blunderPermille).take(profile.budget.maxMoveCandidates)) {
            val path = reach.pathTo(hex) ?: continue
            if (!mayFollow(state, counter, type, path)) continue
            val action = GameAction.MoveCounter(side, counter, path)
            if (reach.destinations.getValue(hex).entersEnemyZone) {
                if (zoneChecks-- <= 0 || !attackWouldPay(runner, action, counter)) continue
            }
            if (runner.tryApply(action)) return
        }
    }

    /** Enemy hexes worth attacking near the side's land counters, best first, and plans for each. */
    private fun planAttacks(runner: PhaseRunner) {
        val budget = profile.budget
        if (budget.maxAttackPlans == 0) return
        val state = runner.state
        val occupancy = Occupancy(context, state)
        val own = ownCounters(state, CounterType.LAND).mapNotNull { hexOf(state, it) }
        val targets =
            occupancy
                .hexes()
                .filter { hex -> isTarget(state, occupancy, hex) && own.any { it.distanceTo(hex) <= PLAN_RANGE } }
                .map { hex -> hex to 1.0 + (assessment.cityAt(hex)?.let(assessment::cityValue) ?: 0.0) }
                .sortedWith(compareByDescending<Pair<HexCoord, Double>> { it.second }.thenBy { it.first })
                .map { it.first }
        for (target in targets.take(budget.maxAttackPlans)) {
            if (runner.exhausted) return
            planAttack(runner, target)
        }
    }

    /**
     * Moves land counters next to [target], nearest first, on a copy of the state until the attack on it
     * is worth making ([AttackJudge]); then makes those moves for real. Nothing moves otherwise.
     *
     * The whole sequence has been applied, in order, to the current state on the copy, and the engine is
     * deterministic, so applying it for real cannot be refused halfway. What could stop it halfway is the
     * budget of actions running out; so the plan is dropped unless the budget has room for every move.
     */
    private fun planAttack(
        runner: PhaseRunner,
        target: HexCoord,
    ) {
        if (attackWorthIt(runner.state, target)) return
        var scratch = runner.state
        val moves = ArrayList<GameAction.MoveCounter>()
        val used = HashSet<CounterId>()
        while (moves.size < profile.budget.maxPlanMovers) {
            val move = nextPlanMove(runner, scratch, target, used) ?: return
            used += move.counter
            scratch = runner.simulateFrom(scratch, move) ?: continue
            moves += move
            if (attackWorthIt(scratch, target)) {
                if (runner.remaining < moves.size) return
                for (planned in moves) if (!runner.tryApply(planned)) return
                return
            }
        }
    }

    /** The cheapest move of an unused land counter onto a free hex next to [target], or null. */
    private fun nextPlanMove(
        runner: PhaseRunner,
        state: GameState,
        target: HexCoord,
        used: Set<CounterId>,
    ): GameAction.MoveCounter? {
        val candidates =
            ownCounters(state, CounterType.LAND)
                .filter { it !in used }
                .mapNotNull { id -> hexOf(state, id)?.let { id to it } }
                .filter { (_, hex) -> hex.distanceTo(target) in 2..PLAN_RANGE }
                .sortedWith(
                    compareBy<Pair<CounterId, HexCoord>> { it.second.distanceTo(target) }.thenBy { it.first.value },
                )
        for ((id, _) in candidates.take(PLAN_CANDIDATES)) {
            val reach = Transport.reachable(context, state, id) ?: continue
            val spot =
                target
                    .neighbors()
                    .filter { it in reach }
                    .sortedWith(compareBy<HexCoord> { reach.destinations.getValue(it).cost }.thenBy { it })
                    .firstOrNull { hex ->
                        reach.pathTo(hex)?.let { mayFollow(state, id, CounterType.LAND, it) } == true
                    }
                    ?: continue
            if (runner.exhausted) return null
            return GameAction.MoveCounter(side, id, reach.pathTo(spot) ?: continue)
        }
        return null
    }

    /** Whether the attack on [target] with every counter of the side next to it now is worth making. */
    private fun attackWorthIt(
        state: GameState,
        target: HexCoord,
    ): Boolean {
        val occupancy = Occupancy(context, state)
        if (!isTarget(state, occupancy, target)) return false
        val attackers =
            target
                .neighbors()
                .flatMap(occupancy::at)
                .filter { id ->
                    val nation = context.counter(id)?.nation ?: return@filter false
                    state.sideOfOrNull(nation) == side && state.isAtWar(nation) && !state.combat.hasFought(id)
                }.sortedBy { it.value }
        if (attackers.isEmpty()) return false
        val preview = Combat.preview(context, state, GameAction.DeclareCombat(side, listOf(target), attackers))
        return preview is CombatPreview.Legal && worthIt(state, preview, listOf(target))
    }

    private fun worthIt(
        state: GameState,
        preview: CombatPreview.Legal,
        targets: List<HexCoord>,
    ): Boolean {
        val judge = assessment.judge
        val value = judge.value(preview, assessment.attackCitiesValue(state, preview, targets))
        return judge.worthAttacking(preview, value)
    }

    /** Whether every counter on [hex] belongs to a nation the side may attack. */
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

    /** Whether every hex [path] enters belongs to a nation the side may be in, and the mover may go there. */
    private fun mayFollow(
        state: GameState,
        counter: CounterId,
        type: CounterType,
        path: List<HexCoord>,
    ): Boolean {
        val nation = context.counter(counter)?.nation ?: return false
        val atWar = state.isAtWar(nation)
        return path.withIndex().all { (index, hex) ->
            if (!countsAsEntry(type, index == path.lastIndex)) return@all true
            val owner = context.map.territoryAt(hex)?.nation ?: return@all true
            val stance = assessment.policy.stanceOf(owner)
            stance == Stance.FRIENDLY || (atWar && stance != Stance.CLOSED)
        }
    }

    /**
     * Whether, after [move], the counter could make the attack its zone of control obliges with a chance of
     * winning that reaches the profile's threshold, with the side's counters next to the targets.
     */
    private fun attackWouldPay(
        runner: PhaseRunner,
        move: GameAction.MoveCounter,
        counter: CounterId,
    ): Boolean {
        val after = runner.simulate(move) ?: return false
        val targets = after.movement.mustAttack[counter]?.sorted() ?: return true
        if (targets.any { hex -> blocksAttack(after, hex) }) return false
        val occupancy = Occupancy(context, after)
        val helpers =
            targets
                .flatMap { it.neighbors() }
                .distinct()
                .flatMap(occupancy::at)
                .distinct()
                .filter { id ->
                    val nation = context.counter(id)?.nation ?: return@filter false
                    id != counter &&
                        after.sideOfOrNull(nation) == side &&
                        after.isAtWar(nation) &&
                        !after.combat.hasFought(id)
                }.sortedBy { it.value }
        val groups = listOf(targets) + if (targets.size > 1) targets.map { listOf(it) } else emptyList()
        return groups.any { group ->
            val preview =
                Combat.preview(
                    context,
                    after,
                    GameAction.DeclareCombat(side, group, listOf(counter) + helpers),
                )
            preview is CombatPreview.Legal && worthIt(after, preview, group)
        }
    }

    /** A target hex the side may not attack: a nation the policy closes stands on it. */
    private fun blocksAttack(
        state: GameState,
        hex: HexCoord,
    ): Boolean =
        state.countersAt(hex).any { id ->
            val nation = context.counter(id)?.nation ?: return@any true
            !assessment.policy.mayAggress(nation)
        }

    /** Cargo aboard gets off onto the best landing hex that leads somewhere. */
    private fun unload(runner: PhaseRunner) {
        val cargo =
            runner.state.counters.entries
                .filter { (id, location) ->
                    location is CounterLocation.Aboard &&
                        context.counter(id)?.nation?.let(runner.state::sideOfOrNull) == side
                }.map { it.key }
                .sortedBy { it.value }
        for (counter in cargo) {
            if (runner.exhausted) return
            disembark(runner, counter)
        }
    }

    private fun disembark(
        runner: PhaseRunner,
        counter: CounterId,
    ): Boolean {
        val occupancy = Occupancy(context, runner.state)
        val options =
            Transport
                .landingOptions(context, runner.state, counter)
                .filter { assessment.connected(it) && mayFollow(runner.state, counter, CounterType.LAND, listOf(it)) }
                .sortedWith(
                    compareByDescending<HexCoord> { score.of(CounterType.LAND, it, occupancy, counter) }.thenBy { it },
                )
        return options.any { runner.tryApply(GameAction.Disembark(side, counter, it)) }
    }

    /** Land counters with no way by land to a wanted city, and that have not moved, by id. */
    private fun stranded(state: GameState): List<CounterId> =
        ownCounters(state, CounterType.LAND).filter { id -> hexOf(state, id)?.let(assessment::connected) == false }

    private fun embarkStranded(runner: PhaseRunner) {
        if (assessment.targetCities.isEmpty()) return
        for (counter in stranded(runner.state)) {
            if (runner.exhausted) return
            val options = Transport.boardingOptions(context, runner.state, counter)
            for ((carrier, path) in options.entries.sortedBy { it.key.value }) {
                if (!mayFollow(runner.state, counter, CounterType.LAND, path)) continue
                if (runner.tryApply(GameAction.Embark(side, counter, carrier, path))) break
            }
        }
    }

    /** Loaded naval counters sail next to the best coast with a way by land to a wanted city, and unload. */
    private fun sailLoaded(runner: PhaseRunner) {
        for (carrier in ownCounters(runner.state, CounterType.NAVAL)) {
            if (runner.exhausted) return
            val cargo = runner.state.countersAboard(carrier)
            if (cargo.isEmpty()) continue
            val reach = Transport.reachable(context, runner.state, carrier) ?: continue
            val occupancy = Occupancy(context, runner.state)
            val best =
                reach.destinations.keys
                    .mapNotNull { hex -> landingValue(occupancy, hex)?.let { hex to it } }
                    .sortedWith(compareByDescending<Pair<HexCoord, Double>> { it.second }.thenBy { it.first })
                    .firstOrNull { (hex, _) ->
                        reach.pathTo(hex)?.let { mayFollow(runner.state, carrier, CounterType.NAVAL, it) } == true
                    } ?: continue
            val path = reach.pathTo(best.first) ?: continue
            if (!runner.tryApply(GameAction.MoveCounter(side, carrier, path))) continue
            for (counter in cargo.sortedBy { it.value }) disembark(runner, counter)
        }
    }

    /** How good a sea hex is to unload next to: the best free land hex beside it that leads somewhere. */
    private fun landingValue(
        occupancy: Occupancy,
        sea: HexCoord,
    ): Double? =
        sea
            .neighbors()
            .filter { hex ->
                context.map.hex(hex)?.isLand == true &&
                    occupancy.at(hex).isEmpty() &&
                    assessment.connected(hex) &&
                    assessment.policy.mayEnter(hex)
            }.maxOfOrNull { hex ->
                val friendly =
                    context.map
                        .territoryAt(hex)
                        ?.nation
                        ?.let { assessment.policy.stanceOf(it) == Stance.FRIENDLY } ==
                        true
                assessment.advanceValue(hex) + (if (friendly) SAFE_LANDING else 0.0) -
                    LANDING_THREAT * assessment.threatAt(hex)
            }

    /** Empty naval counters that can carry sail next to the nearest land counter waiting for them. */
    private fun sailToStranded(runner: PhaseRunner) {
        val waiting = stranded(runner.state).mapNotNull { hexOf(runner.state, it) }.toMutableList()
        if (waiting.isEmpty() || assessment.targetCities.isEmpty()) return
        val capacity = context.ruleset.config.transport
        for (carrier in ownCounters(runner.state, CounterType.NAVAL)) {
            if (runner.exhausted || waiting.isEmpty()) return
            if (runner.state.countersAboard(carrier).isNotEmpty()) continue
            if (Transport.capacityOf(capacity, CounterType.NAVAL) == 0) return
            val from = hexOf(runner.state, carrier) ?: continue
            if (waiting.any { it.isAdjacentTo(from) }) {
                waiting.removeAll { it.isAdjacentTo(from) }
                continue
            }
            val reach: Reach = Transport.reachable(context, runner.state, carrier) ?: continue
            val target = waiting.minWithOrNull(compareBy<HexCoord> { it.distanceTo(from) }.thenBy { it }) ?: return
            val destination =
                reach.destinations.keys
                    .minWithOrNull(compareBy<HexCoord> { it.distanceTo(target) }.thenBy { it })
                    ?.takeIf { it.distanceTo(target) < from.distanceTo(target) } ?: continue
            val path = reach.pathTo(destination) ?: continue
            if (!mayFollow(runner.state, carrier, CounterType.NAVAL, path)) continue
            if (runner.tryApply(GameAction.MoveCounter(side, carrier, path)) && destination.isAdjacentTo(target)) {
                waiting.remove(target)
            }
        }
    }

    private companion object {
        /** Score a move has to win over staying put. */
        const val MIN_GAIN = 0.05
        const val SAFE_LANDING = 0.5
        const val LANDING_THREAT = 0.1

        /** Distance from a target within which land counters are called to an attack plan. */
        const val PLAN_RANGE = 6

        /** Nearest counters whose reach is worked out for each step of a plan. */
        const val PLAN_CANDIDATES = 6
    }
}

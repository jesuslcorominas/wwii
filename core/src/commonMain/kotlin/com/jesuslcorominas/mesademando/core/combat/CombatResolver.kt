package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.ruleset.CombatRules
import com.jesuslcorominas.mesademando.core.ruleset.CombatSystem

/**
 * A combat system: who may fight together, how a combat is resolved and how likely each result is. One
 * implementation per [CombatSystem] variant; [CombatResolvers.of] picks it from the configuration, so no
 * rule asks which preset is played.
 *
 * [resolve] and [odds] follow the same rules: the odds are exactly the frequencies [resolve] gives with
 * a fair [FaceSource].
 */
interface CombatResolver {
    /** Most counters each side may bring to a combat, or null for no limit. */
    val maxCountersPerSide: Int?

    /** Why these counters cannot fight together under this system (number and adjacency), or null. */
    fun participationIssue(battle: Battle): CombatRejection?

    /** Resolves [battle] throwing the dice of [source]. */
    fun resolve(
        battle: Battle,
        source: FaceSource,
    ): BattleOutcome

    /** The exact odds of [battle]. Pure: throws nothing. */
    fun odds(battle: Battle): CombatOdds
}

/** The only place that turns the configured [CombatSystem] into its [CombatResolver]. */
object CombatResolvers {
    fun of(rules: CombatRules): CombatResolver =
        when (val system = rules.system) {
            is CombatSystem.ScaledDie -> ScaledDieResolver(system)
            is CombatSystem.UnitRolls ->
                UnitRollsResolver(system, rules.loser, rules.combinedAttack.bothAttackersLostFrom)
        }
}

/**
 * Odds of a combat: how likely each side is to win (or the combat to have no effect) and how many
 * counters each side loses: `attackerLosses[n]` is the probability that exactly n attackers fall. Each
 * list goes from 0 to the number of counters of its side and adds up to 1.
 */
data class CombatOdds(
    val attackerWins: Double,
    val defenderWins: Double,
    val noEffect: Double,
    val attackerLosses: List<Double>,
    val defenderLosses: List<Double>,
) {
    val expectedAttackerLosses: Double get() = attackerLosses.withIndex().sumOf { (n, p) -> n * p }
    val expectedDefenderLosses: Double get() = defenderLosses.withIndex().sumOf { (n, p) -> n * p }
}

/** Every attacker next to every defender. */
internal fun allAdjacent(battle: Battle): CombatRejection? {
    for (attacker in battle.attackers) {
        val apart = battle.defenders.firstOrNull { !attacker.hex.isAdjacentTo(it.hex) } ?: continue
        return CombatRejection.NotAdjacent(attacker.id, apart.hex)
    }
    return null
}

/** Every attacker next to some defender and every defender next to some attacker. */
internal fun eachTouches(battle: Battle): CombatRejection? {
    battle.attackers
        .firstOrNull { attacker -> battle.defenders.none { attacker.hex.isAdjacentTo(it.hex) } }
        ?.let { return CombatRejection.NotAdjacent(it.id, null) }
    battle.defenders
        .firstOrNull { defender -> battle.attackers.none { defender.hex.isAdjacentTo(it.hex) } }
        ?.let { return CombatRejection.NoAttackerNextTo(it.hex) }
    return null
}

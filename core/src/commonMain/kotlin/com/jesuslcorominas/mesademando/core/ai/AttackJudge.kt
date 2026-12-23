package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.combat.Fighter
import com.jesuslcorominas.mesademando.core.game.GameContext

/**
 * Whether an attack is worth making, the same for the combat phase and for the moves that prepare one.
 *
 * When the combat system eliminates the losing side (`CombatRules.eliminatesLoser`), the whole stake is at
 * risk, so the attack is judged by its expected exchange: what it is expected to take (enemy counters and
 * the city) against what it is expected to lose, each counter weighed by its combat factor relative to the
 * mean of the rules, and own losses by `lossAversion`. It is worth it when that exchange is positive, at any
 * chance of winning. Otherwise (losers retreat) it is worth it when the chance of winning reaches
 * `minAttackOdds`, and the value counts counters without weighing them.
 */
internal class AttackJudge(
    context: GameContext,
    private val profile: AiProfile,
) {
    private val combat = context.ruleset.config.combat

    /** Whether the rules eliminate the losing side, which makes the exchange the criterion. */
    val byExchange: Boolean = combat.eliminatesLoser

    private val meanFactor: Double = combat.factors.values.average()

    /** Worth of one counter of [type]: its combat factor relative to the mean factor of the rules. */
    fun worthOf(type: CounterType): Double = combat.factorOf(type) / meanFactor

    /** Expected value of the attack of [preview], on hexes whose cities are worth [cities] in all. */
    fun value(
        preview: CombatPreview.Legal,
        cities: Double,
    ): Double {
        val odds = preview.odds
        val city = odds.attackerWins * profile.cityAttackBonus * cities
        if (!byExchange) {
            return odds.expectedDefenderLosses - profile.lossAversion * odds.expectedAttackerLosses + city
        }
        return odds.expectedDefenderLosses * meanWorth(preview.battle.defenders) -
            profile.lossAversion * odds.expectedAttackerLosses * meanWorth(preview.battle.attackers) + city
    }

    /** Whether an attack with chance of winning [winOdds] and [value] is worth making by choice. */
    fun worthAttacking(
        winOdds: Double,
        value: Double,
    ): Boolean = if (byExchange) value > 0.0 else winOdds >= profile.minAttackOdds

    /** Mean worth of [fighters], which a battle never leaves empty. */
    private fun meanWorth(fighters: List<Fighter>): Double = fighters.map { worthOf(it.type) }.average()
}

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
 * the cities winning would take, `Assessment.attackCitiesValue`) against what it is expected to lose, each
 * counter weighed by its combat factor relative to the mean of the rules, and own losses by `lossAversion`.
 * It is worth it when that exchange is more than [EXCHANGE_MARGIN] times the worth at stake, at any chance of
 * winning. Otherwise (losers retreat) it is worth it when the chance of winning reaches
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

    /**
     * Whether the attack of [preview], with [value], is worth making by choice. By exchange, the value has to
     * be more than [EXCHANGE_MARGIN] times the worth of the attackers at stake.
     */
    fun worthAttacking(
        preview: CombatPreview.Legal,
        value: Double,
    ): Boolean =
        if (byExchange) {
            value > EXCHANGE_MARGIN * preview.battle.attackers.sumOf { worthOf(it.type) }
        } else {
            preview.odds.attackerWins >= profile.minAttackOdds
        }

    /** Mean worth of [fighters], which a battle never leaves empty. */
    private fun meanWorth(fighters: List<Fighter>): Double = fighters.map { worthOf(it.type) }.average()

    private companion object {
        /**
         * Share of the worth at stake an attack has to gain, beyond breaking even, to be worth it. Without it,
         * an even fight for a city is worth it, and the side with the initiative and more counters nearby wins
         * the short games by attrition. Measured with the campaign and the scenarios (see the balance docs).
         */
        const val EXCHANGE_MARGIN = 0.4
    }
}

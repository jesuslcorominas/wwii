package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.Battle
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatOdds
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.combat.Fighter
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How the AI weighs the counters of an attack and which criterion it uses, read from the rules. */
class AttackJudgeTest {
    @Test
    fun `with equal combat factors every counter is worth one, so the exchange counts counters`() {
        val judge = AttackJudge(Europe1939AiWorld.context(Europe1939Rulesets.classic), AiProfiles.NORMAL)
        assertTrue(judge.byExchange)
        for (type in CounterType.entries) assertEquals(1.0, judge.worthOf(type), 1e-9)
    }

    @Test
    fun `with different combat factors each counter is worth its factor over the mean`() {
        val context = Europe1939AiWorld.context(Europe1939Rulesets.advanced)
        val judge = AttackJudge(context, AiProfiles.NORMAL)
        assertFalse(judge.byExchange)
        val factors = context.ruleset.config.combat.factors
        val mean = factors.values.average()
        for ((type, factor) in factors) assertEquals(factor / mean, judge.worthOf(type), 1e-9)
        assertEquals(factors.size.toDouble(), CounterType.entries.sumOf(judge::worthOf), 1e-9)
    }

    @Test
    fun `by exchange it needs a margin over the stake at any odds, otherwise the threshold decides`() {
        // One land counter against one, all or nothing, at the given chance of winning.
        val unlikely = preview(win = 0.1)
        val likely = preview(win = 0.99)
        val classic = AttackJudge(Europe1939AiWorld.context(Europe1939Rulesets.classic), AiProfiles.NORMAL)
        // The stake is one counter worth 1: the value has to be above 0.4.
        assertTrue(classic.worthAttacking(unlikely, value = 0.41))
        assertFalse(classic.worthAttacking(likely, value = 0.4))
        val advanced = AttackJudge(Europe1939AiWorld.context(Europe1939Rulesets.advanced), AiProfiles.NORMAL)
        assertTrue(advanced.worthAttacking(preview(AiProfiles.NORMAL.minAttackOdds), value = -1.0))
        assertFalse(advanced.worthAttacking(preview(AiProfiles.NORMAL.minAttackOdds - 0.01), value = 5.0))
    }

    @Test
    fun `by exchange the losses are weighed by the worth of the counters`() {
        val judge = AttackJudge(Europe1939AiWorld.context(Europe1939Rulesets.classic), AiProfiles.NORMAL)
        // Equal factors: winning half the time one for one is even, and the city adds its chance times its worth.
        assertEquals(0.0, judge.value(preview(win = 0.5), cities = 0.0), 1e-9)
        assertEquals(0.5 * AiProfiles.NORMAL.cityAttackBonus * 3.0, judge.value(preview(win = 0.5), cities = 3.0), 1e-9)
    }

    @Test
    fun `by exchange with different factors the losses of each side weigh the mean worth of its counters`() {
        val judge = eliminatingJudge()
        assertTrue(judge.byExchange)
        val land = LAND_FACTOR / MEAN_FACTOR
        val naval = NAVAL_FACTOR / MEAN_FACTOR
        val aversion = AiProfiles.NORMAL.lossAversion

        val dearDefender = judge.value(preview(0.5, defender = CounterType.NAVAL), cities = 0.0)
        val dearAttacker = judge.value(preview(0.5, listOf(CounterType.NAVAL)), cities = 0.0)
        val mixed = listOf(CounterType.LAND, CounterType.NAVAL)
        val mixedAttackers = judge.value(preview(0.5, mixed), cities = 0.0)

        assertEquals(0.5 * naval - aversion * 0.5 * land, dearDefender, 1e-9)
        assertEquals(0.5 * land - aversion * 0.5 * naval, dearAttacker, 1e-9)
        // Losing half the time means losing both attackers half the time.
        assertEquals(0.5 * land - aversion * 0.5 * (land + naval), mixedAttackers, 1e-9)
    }

    @Test
    fun `by exchange with different factors the margin is a share of the worth at stake`() {
        val judge = eliminatingJudge()
        val stakes =
            mapOf(
                listOf(CounterType.LAND) to LAND_FACTOR / MEAN_FACTOR,
                listOf(CounterType.NAVAL) to NAVAL_FACTOR / MEAN_FACTOR,
                listOf(CounterType.LAND, CounterType.NAVAL) to (LAND_FACTOR + NAVAL_FACTOR) / MEAN_FACTOR,
            )

        for ((attackers, stake) in stakes) {
            val attack = preview(0.5, attackers)
            assertTrue(judge.worthAttacking(attack, value = 0.4 * stake + 0.001), "$attackers above the margin")
            assertFalse(judge.worthAttacking(attack, value = 0.4 * stake - 0.001), "$attackers below the margin")
        }
    }

    @Test
    fun `when losers retreat the losses count counters whatever their factors`() {
        val judge = AttackJudge(Europe1939AiWorld.context(Europe1939Rulesets.advanced), AiProfiles.NORMAL)
        val even = 0.5 - AiProfiles.NORMAL.lossAversion * 0.5

        assertEquals(even, judge.value(preview(0.5, defender = CounterType.NAVAL), cities = 0.0), 1e-9)
        assertEquals(even, judge.value(preview(0.5, listOf(CounterType.NAVAL)), cities = 0.0), 1e-9)
    }

    /** The judge of rules that eliminate the losers, with a different combat factor for each type. */
    private fun eliminatingJudge(): AttackJudge {
        val advanced = Europe1939Rulesets.advanced
        val factors = mapOf(CounterType.LAND to 2, CounterType.NAVAL to 6, CounterType.AIR to 1)
        val combat = advanced.config.combat.copy(factors = factors, loser = LoserOutcome.Eliminated)
        val preset = advanced.copy(config = advanced.config.copy(combat = combat))
        return AttackJudge(Europe1939AiWorld.context(preset), AiProfiles.NORMAL)
    }

    /** All or nothing: [attackers] against one [defender], with [win] as the chance of winning. */
    private fun preview(
        win: Double,
        attackers: List<CounterType> = listOf(CounterType.LAND),
        defender: CounterType = CounterType.LAND,
    ): CombatPreview.Legal {
        val attacking =
            attackers.mapIndexed { i, type -> Fighter(CounterId("a$i"), type, HexCoord(0, i), factor = 1) }
        val defending = Fighter(CounterId("d"), defender, HexCoord(1, 0), factor = 1)
        val odds =
            CombatOdds(
                attackerWins = win,
                defenderWins = 1.0 - win,
                noEffect = 0.0,
                attackerLosses = listOf(win) + List(attackers.size - 1) { 0.0 } + (1.0 - win),
                defenderLosses = listOf(1.0 - win, win),
            )
        return CombatPreview.Legal(Battle(BattleKind.SURFACE, attacking, listOf(defending)), odds)
    }

    /** The factors of [eliminatingJudge]: land, naval and the mean of the three types. */
    private companion object {
        const val LAND_FACTOR = 2.0
        const val NAVAL_FACTOR = 6.0
        const val MEAN_FACTOR = 3.0
    }
}

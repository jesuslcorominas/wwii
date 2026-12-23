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

    private fun preview(win: Double): CombatPreview.Legal {
        val attacker = Fighter(CounterId("a"), CounterType.LAND, HexCoord(0, 0), factor = 1)
        val defender = Fighter(CounterId("d"), CounterType.LAND, HexCoord(1, 0), factor = 1)
        val odds =
            CombatOdds(
                attackerWins = win,
                defenderWins = 1.0 - win,
                noEffect = 0.0,
                attackerLosses = listOf(win, 1.0 - win),
                defenderLosses = listOf(1.0 - win, win),
            )
        return CombatPreview.Legal(Battle(BattleKind.SURFACE, listOf(attacker), listOf(defender)), odds)
    }
}

package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterType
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
    fun `by exchange a positive value is worth it at any odds, otherwise the threshold decides`() {
        val classic = AttackJudge(Europe1939AiWorld.context(Europe1939Rulesets.classic), AiProfiles.NORMAL)
        assertTrue(classic.worthAttacking(winOdds = 0.1, value = 0.01))
        assertFalse(classic.worthAttacking(winOdds = 0.99, value = 0.0))
        val advanced = AttackJudge(Europe1939AiWorld.context(Europe1939Rulesets.advanced), AiProfiles.NORMAL)
        assertTrue(advanced.worthAttacking(winOdds = AiProfiles.NORMAL.minAttackOdds, value = -1.0))
        assertFalse(advanced.worthAttacking(winOdds = AiProfiles.NORMAL.minAttackOdds - 0.01, value = 5.0))
    }
}

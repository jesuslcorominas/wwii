package com.jesuslcorominas.mesademando.core.ruleset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Whether the losing side of a combat is eliminated follows from the combat system and the loser outcome. */
class CombatLoserTest {
    private val scaled = TestRulesets.scaled().config.combat
    private val unitRolls = TestRulesets.unitRolls().config.combat
    private val retreat = LoserOutcome.Retreat(winnerMayAdvance = true, friendlyStandCheck = false)

    @Test
    fun `a scaled die always eliminates the loser, whatever the loser outcome says`() {
        assertTrue(scaled.system.alwaysEliminatesLoser)
        assertTrue(scaled.copy(loser = LoserOutcome.Eliminated).eliminatesLoser)
        assertTrue(scaled.copy(loser = retreat).eliminatesLoser)
    }

    @Test
    fun `with unit rolls the loser outcome decides`() {
        assertFalse(unitRolls.system.alwaysEliminatesLoser)
        assertTrue(unitRolls.copy(loser = LoserOutcome.Eliminated).eliminatesLoser)
        assertFalse(unitRolls.copy(loser = retreat).eliminatesLoser)
    }

    @Test
    fun `the derived value is not part of equality`() {
        val retreating = unitRolls.copy(loser = retreat)
        assertEquals(retreating, unitRolls.copy(loser = retreat))
        assertEquals(retreating.hashCode(), unitRolls.copy(loser = retreat).hashCode())
    }
}

package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.catalog.CounterType
import com.jesuslcorominas.wwii.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * The parts of the rules that keep a collection are not data classes, so that they can keep a copy of their
 * own: changing the caller's list or map afterwards does not change them. They still compare, hash, print
 * and copy like data classes.
 */
class RulesCopiesTest {
    private val factors = mapOf(CounterType.LAND to 1, CounterType.NAVAL to 2, CounterType.AIR to 3)
    private val tieBreak = InitiativeTieBreak.REVERSE_PREVIOUS_ORDER

    @Test
    fun movementRules() {
        val source = factors.toMutableMap()
        val rules = MovementRules(source, 1)
        source[CounterType.LAND] = 0
        source.remove(CounterType.AIR)

        assertEquals(factors, rules.factors)
        assertEquals(1, rules.factorOf(CounterType.LAND))
        assertEquals(MovementRules(factors, 1), rules)
        assertEquals(MovementRules(factors, 1).hashCode(), rules.hashCode())
        assertNotEquals(MovementRules(factors, 2), rules)
        assertEquals("MovementRules(factors=$factors, riverCrossingCost=1)", rules.toString())
        assertEquals(MovementRules(factors, 4), rules.copy(riverCrossingCost = 4))
    }

    @Test
    fun combatRules() {
        val source = factors.toMutableMap()
        val base = TestRulesets.scaled().config.combat
        val rules = base.copy(factors = source)
        source[CounterType.LAND] = 0

        assertEquals(factors, rules.factors)
        val same =
            CombatRules(
                factors,
                base.system,
                base.combinedAttack,
                base.riverDefenseBonus,
                base.multipleZones,
                base.loser,
            )
        assertEquals(same, rules)
        assertEquals(same.hashCode(), rules.hashCode())
        assertNotEquals(same.copy(riverDefenseBonus = 1), rules)
        assertEquals(1, rules.copy(riverDefenseBonus = 1).riverDefenseBonus)
        assertEquals(
            "CombatRules(factors=$factors, system=${base.system}, combinedAttack=${base.combinedAttack}, " +
                "riverDefenseBonus=${base.riverDefenseBonus}, multipleZones=${base.multipleZones}, loser=${base.loser})",
            rules.toString(),
        )
    }

    @Test
    fun scaledDie() {
        val source = mutableListOf(1, 2, 3)
        val die = CombatSystem.ScaledDie(source, 2)
        source.clear()

        assertEquals(listOf(1, 2, 3), die.faces)
        assertEquals(CombatSystem.ScaledDie(listOf(1, 2, 3), 2), die)
        assertEquals(CombatSystem.ScaledDie(listOf(1, 2, 3), 2).hashCode(), die.hashCode())
        assertNotEquals(CombatSystem.ScaledDie(listOf(1, 2, 3), null), die)
        assertEquals("ScaledDie(faces=[1, 2, 3], maxCountersPerSide=2)", die.toString())
        assertEquals(CombatSystem.ScaledDie(listOf(1, 2, 3), null), die.copy(maxCountersPerSide = null))
    }

    @Test
    fun unitRolls() {
        val source = mutableListOf(1, 2, 3)
        val die = CombatSystem.UnitRolls(source)
        source += 4

        assertEquals(listOf(1, 2, 3), die.faces)
        assertEquals(CombatSystem.UnitRolls(listOf(1, 2, 3)), die)
        assertEquals(CombatSystem.UnitRolls(listOf(1, 2, 3)).hashCode(), die.hashCode())
        assertEquals("UnitRolls(faces=[1, 2, 3])", die.toString())
        assertEquals(CombatSystem.UnitRolls(listOf(5, 6)), die.copy(faces = listOf(5, 6)))
    }

    @Test
    fun turnOrder() {
        val fixed = TurnOrderRule.Fixed(listOf(Side.AXIS))
        val source = mutableListOf(TurnOrderSegment(1, fixed))
        val order = TurnOrder(source)
        source.clear()

        assertEquals(listOf(TurnOrderSegment(1, fixed)), order.segments)
        assertEquals(fixed, order.ruleFor(1))
        assertEquals(TurnOrder(listOf(TurnOrderSegment(1, fixed))), order)
        assertEquals(TurnOrder(listOf(TurnOrderSegment(1, fixed))).hashCode(), order.hashCode())
        assertEquals("TurnOrder(segments=[TurnOrderSegment(fromTurn=1, rule=Fixed(sides=[AXIS]))])", order.toString())
        val other = TurnOrderSegment(1, TurnOrderRule.Fixed(listOf(Side.USSR)))
        assertEquals(TurnOrder(listOf(other)), order.copy(segments = listOf(other)))
    }

    @Test
    fun fixedOrder() {
        val source = mutableListOf(Side.AXIS, Side.USSR)
        val rule = TurnOrderRule.Fixed(source)
        source.reverse()

        assertEquals(listOf(Side.AXIS, Side.USSR), rule.sides)
        assertEquals(TurnOrderRule.Fixed(listOf(Side.AXIS, Side.USSR)), rule)
        assertEquals(TurnOrderRule.Fixed(listOf(Side.AXIS, Side.USSR)).hashCode(), rule.hashCode())
        assertNotEquals(TurnOrderRule.Fixed(listOf(Side.USSR, Side.AXIS)), rule)
        assertEquals("Fixed(sides=[AXIS, USSR])", rule.toString())
        assertEquals(TurnOrderRule.Fixed(listOf(Side.USSR)), rule.copy(sides = listOf(Side.USSR)))
    }

    @Test
    fun initiativeOrder() {
        val sides = mutableListOf(Side.AXIS, Side.USSR)
        val faces = mutableListOf(1, 2)
        val rule = TurnOrderRule.Initiative(sides, tieBreak, faces)
        sides.clear()
        faces.clear()

        assertEquals(listOf(Side.AXIS, Side.USSR), rule.sides)
        assertEquals(listOf(1, 2), rule.faces)
        val same = TurnOrderRule.Initiative(listOf(Side.AXIS, Side.USSR), tieBreak, listOf(1, 2))
        assertEquals(same, rule)
        assertEquals(same.hashCode(), rule.hashCode())
        assertNotEquals(same.copy(faces = listOf(1, 3)), rule)
        assertEquals("Initiative(sides=[AXIS, USSR], tieBreak=REVERSE_PREVIOUS_ORDER, faces=[1, 2])", rule.toString())
        assertEquals(listOf(Side.USSR), rule.copy(sides = listOf(Side.USSR)).sides)
    }
}

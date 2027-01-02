package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.SpecialId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The parts of the rules that keep a collection are not data classes, so that they can keep a copy of their
 * own: changing the caller's list or map afterwards does not change them. They still compare, hash, print
 * and copy like data classes.
 */
class RulesCopiesTest {
    private val factors = mapOf(CounterType.LAND to 1, CounterType.NAVAL to 2, CounterType.AIR to 3)
    private val tieBreak = InitiativeTieBreak.REVERSE_PREVIOUS_ORDER
    private val alfa = CityId("alfa")
    private val bravo = CityId("bravo")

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

    @Test
    fun holdAllCities() {
        val source = mutableListOf(alfa, bravo)
        val condition = CityVictoryCondition.HoldAll(source)
        source.clear()

        assertEquals(listOf(alfa, bravo), condition.cities)
        assertEquals(CityVictoryCondition.HoldAll(listOf(alfa, bravo)), condition)
        assertEquals(CityVictoryCondition.HoldAll(listOf(alfa, bravo)).hashCode(), condition.hashCode())
        assertNotEquals(CityVictoryCondition.HoldAll(listOf(alfa)), condition)
        assertEquals("HoldAll(cities=[alfa, bravo])", condition.toString())
        assertEquals(CityVictoryCondition.HoldAll(listOf(bravo)), condition.copy(cities = listOf(bravo)))
    }

    @Test
    fun holdAtLeastAtEnd() {
        // Emptying the caller's list once built would leave a minimum of 2 over no city at all.
        val source = mutableListOf(alfa, bravo)
        val condition = CityVictoryCondition.HoldAtLeastAtEnd(source, minimum = 2)
        source.clear()

        assertEquals(listOf(alfa, bravo), condition.cities)
        val same = CityVictoryCondition.HoldAtLeastAtEnd(listOf(alfa, bravo), 2)
        assertEquals(same, condition)
        assertEquals(same.hashCode(), condition.hashCode())
        assertNotEquals(same.copy(minimum = 1), condition)
        assertEquals("HoldAtLeastAtEnd(cities=[alfa, bravo], minimum=2, sides=null)", condition.toString())
        assertEquals(1, condition.copy(minimum = 1).minimum)

        // The sides are copied too: emptying the set of the caller would leave a goal no coalition can meet.
        val sides = mutableSetOf(Side.AXIS)
        val sided = CityVictoryCondition.HoldAtLeastAtEnd(listOf(alfa, bravo), 2, sides)
        sides.clear()
        assertEquals(setOf(Side.AXIS), sided.sides)
        assertNotEquals(same, sided)
        assertEquals(sided, same.copy(sides = setOf(Side.AXIS)))
        assertEquals(sided.hashCode(), same.copy(sides = setOf(Side.AXIS)).hashCode())
    }

    @Test
    fun cityVictoryRules() {
        val holdAll = CityVictoryCondition.HoldAll(listOf(alfa))
        val source = mutableListOf<CityVictoryCondition>(holdAll)
        val rules = CityVictoryRules(source)
        source.clear()

        assertEquals(listOf(holdAll), rules.conditions)
        assertEquals(CityVictoryRules(listOf(holdAll)), rules)
        assertEquals(CityVictoryRules(listOf(holdAll)).hashCode(), rules.hashCode())
        assertNotEquals(CityVictoryRules(emptyList()), rules)
        assertEquals("CityVictoryRules(conditions=[HoldAll(cities=[alfa])])", rules.toString())
        assertEquals(CityVictoryRules(emptyList()), rules.copy(conditions = emptyList()))
    }

    @Test
    fun onlySomeSpecials() {
        val a = SpecialId("a")
        val b = SpecialId("b")
        val source = mutableSetOf(a, b)
        val only = SpecialSelection.Only(source)
        source.clear()

        assertEquals(setOf(a, b), only.ids)
        assertTrue(only.isActive(a))
        assertEquals(SpecialSelection.Only(setOf(b, a)), only)
        assertEquals(SpecialSelection.Only(setOf(b, a)).hashCode(), only.hashCode())
        assertNotEquals(SpecialSelection.Only(setOf(a)), only)
        assertEquals("Only(ids=[a, b])", only.toString())
        assertEquals(SpecialSelection.Only(setOf(a)), only.copy(ids = setOf(a)))
    }

    @Test
    fun aConfigWithCopiedPartsKeepsItsEquality() {
        // RulesMismatch compares configs: a caller's list changed afterwards must not change the comparison.
        val config = TestRulesets.unitRolls().config
        val cities = config.cityVictory.conditions.toMutableList()
        val copied = config.copy(cityVictory = CityVictoryRules(cities))
        cities.clear()

        assertEquals(config, copied)
        assertEquals(config.hashCode(), copied.hashCode())
    }
}

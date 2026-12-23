package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.SpecialId
import com.jesuslcorominas.mesademando.core.setup.TestSetups
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RulesConfigTest {
    private val factors = mapOf(CounterType.LAND to 1, CounterType.NAVAL to 1, CounterType.AIR to 1)

    @Test
    fun factorsNeedEveryTypeAndPositiveValues() {
        assertFailsWith<IllegalArgumentException> { MovementRules(factors - CounterType.AIR, 1) }
        assertFailsWith<IllegalArgumentException> { MovementRules(factors + (CounterType.AIR to 0), 1) }
        assertFailsWith<IllegalArgumentException> { MovementRules(factors, -1) }
        val combat = TestRulesets.scaled().config.combat
        assertFailsWith<IllegalArgumentException> { combat.copy(factors = factors - CounterType.LAND) }
        assertFailsWith<IllegalArgumentException> { combat.copy(riverDefenseBonus = -1) }
    }

    @Test
    fun combatSystemsCheckTheirDie() {
        assertFailsWith<IllegalArgumentException> { CombatSystem.ScaledDie(listOf(3), 2) }
        assertFailsWith<IllegalArgumentException> { CombatSystem.ScaledDie(listOf(0, 1, 2), 2) }
        assertFailsWith<IllegalArgumentException> { CombatSystem.ScaledDie(listOf(1, 2), 0) }
        assertFailsWith<IllegalArgumentException> { CombatSystem.UnitRolls(listOf(5)) }
        CombatSystem.ScaledDie(listOf(1, 2), null)
        assertFailsWith<IllegalArgumentException> { CombinedAttackRules(0, 1, 1, null, false) }
    }

    @Test
    fun terrainAndTransportValuesAreChecked() {
        assertFailsWith<IllegalArgumentException> { MountainMovement.PenaltyWhenCrossed(0) }
        assertFailsWith<IllegalArgumentException> { MountainMovement.CostPerHex(1) }
        assertFailsWith<IllegalArgumentException> { MountainDefense.MultiplyFactor(1) }
        assertFailsWith<IllegalArgumentException> { MountainDefense.AddToRoll(0) }
        assertFailsWith<IllegalArgumentException> { PassOverRule.OwnSurface(-1) }
        assertFailsWith<IllegalArgumentException> { TransportRules(0, 1, EmbarkCost.WholeMovement, null) }
        assertFailsWith<IllegalArgumentException> { TransportRules(1, 0, EmbarkCost.WholeMovement, null) }
        assertFailsWith<IllegalArgumentException> { EmbarkCost.Points(-1, 0) }
        assertFailsWith<IllegalArgumentException> { StraitBridge(0, 1) }
    }

    @Test
    fun turnOrderSegmentsStartInTurnOneAndGrow() {
        val fixed = TurnOrderRule.Fixed(listOf(Side.AXIS, Side.USSR))
        assertFailsWith<IllegalArgumentException> { TurnOrder(emptyList()) }
        assertFailsWith<IllegalArgumentException> { TurnOrder(listOf(TurnOrderSegment(2, fixed))) }
        assertFailsWith<IllegalArgumentException> {
            TurnOrder(listOf(TurnOrderSegment(1, fixed), TurnOrderSegment(1, fixed)))
        }
        assertFailsWith<IllegalArgumentException> { TurnOrderRule.Fixed(emptyList()) }
        assertFailsWith<IllegalArgumentException> { TurnOrderRule.Fixed(listOf(Side.AXIS, Side.AXIS)) }
        assertFailsWith<IllegalArgumentException> { TurnOrderRule.Fixed(listOf(Side.NEUTRAL)) }
        val tieBreak = InitiativeTieBreak.REVERSE_PREVIOUS_ORDER
        assertFailsWith<IllegalArgumentException> { TurnOrderRule.Initiative(listOf(Side.AXIS), tieBreak, listOf(1)) }
        assertFailsWith<IllegalArgumentException> { TurnOrderRule.Initiative(listOf(Side.AXIS), tieBreak, emptyList()) }
        assertFailsWith<IllegalArgumentException> {
            TurnOrderRule.Initiative(
                listOf(Side.AXIS),
                tieBreak,
                listOf(0, 1),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            TurnOrderRule.Initiative(
                listOf(Side.AXIS),
                tieBreak,
                listOf(-1, 2),
            )
        }
        assertFailsWith<IllegalArgumentException> { TurnOrderRule.Initiative(emptyList(), tieBreak, DIE_FACES) }
    }

    @Test
    fun ruleForPicksTheSegmentInForce() {
        val first = TurnOrderRule.Fixed(listOf(Side.AXIS, Side.USSR))
        val second =
            TurnOrderRule.Initiative(listOf(Side.USSR, Side.AXIS), InitiativeTieBreak.REVERSE_PREVIOUS_ORDER, DIE_FACES)
        val order = TurnOrder(listOf(TurnOrderSegment(1, first), TurnOrderSegment(4, second)))
        assertEquals(first, order.ruleFor(0))
        assertEquals(first, order.ruleFor(3))
        assertEquals(second, order.ruleFor(4))
        assertEquals(second, order.ruleFor(40))
    }

    @Test
    fun cityConditionsCheckTheirCities() {
        val cities = listOf(CityId("a"), CityId("b"))
        assertFailsWith<IllegalArgumentException> { CityVictoryCondition.HoldAll(emptyList()) }
        assertFailsWith<IllegalArgumentException> { CityVictoryCondition.HoldAll(cities + CityId("a")) }
        assertFailsWith<IllegalArgumentException> { CityVictoryCondition.HoldAtLeastAtEnd(cities, 0) }
        assertFailsWith<IllegalArgumentException> { CityVictoryCondition.HoldAtLeastAtEnd(cities, 3) }
        CityVictoryCondition.HoldAtLeastAtEnd(cities, 2)
    }

    @Test
    fun theSidesOfAMajorityAreOptionalButNeverEmptyOrNeutral() {
        val cities = listOf(CityId("a"), CityId("b"))
        assertFailsWith<IllegalArgumentException> { CityVictoryCondition.HoldAtLeastAtEnd(cities, 1, emptySet()) }
        assertFailsWith<IllegalArgumentException> {
            CityVictoryCondition.HoldAtLeastAtEnd(cities, 1, setOf(Side.AXIS, Side.NEUTRAL))
        }
        val any = CityVictoryCondition.HoldAtLeastAtEnd(cities, 1)
        val axis = CityVictoryCondition.HoldAtLeastAtEnd(cities, 1, setOf(Side.AXIS))

        assertTrue(any.appliesTo(listOf(Side.AXIS)) && any.appliesTo(listOf(Side.WESTERN_ALLIES, Side.USSR)))
        assertTrue(axis.appliesTo(listOf(Side.AXIS)))
        assertFalse(axis.appliesTo(listOf(Side.WESTERN_ALLIES, Side.USSR)))
        assertNotEquals(any, axis)
        assertEquals(axis, any.copy(sides = setOf(Side.AXIS)))
        assertEquals(setOf(Side.AXIS), axis.copy(minimum = 2).sides)
    }

    @Test
    fun specialSelectionDecidesWhichSpecialsAreActive() {
        val setup = TestSetups.valid()
        val ids = setup.specials.map { it.id }
        assertTrue(ids.isNotEmpty(), "the test setup has specials")
        assertEquals(emptyList(), SpecialSelection.None.activeSpecials(setup))
        assertEquals(setup.specials, SpecialSelection.All.activeSpecials(setup))
        val only = SpecialSelection.Only(setOf(ids.first(), SpecialId("unknown")))
        assertEquals(listOf(setup.specials.first()), only.activeSpecials(setup))
        assertTrue(only.isActive(ids.first()))
        assertFalse(SpecialSelection.None.isActive(ids.first()))
    }

    @Test
    fun warEntryListsEachNationOnce() {
        val entry = DelayedEntry(NationId("SUN"), 5, unlessAttacked = true)
        assertFailsWith<IllegalArgumentException> { WarEntryRules(listOf(entry, entry.copy(earliestTurn = 6))) }
        assertFailsWith<IllegalArgumentException> { DelayedEntry(NationId("SUN"), 0, true) }
        val rules = WarEntryRules(listOf(entry))
        assertEquals(entry, rules.entryOf(NationId("SUN")))
        assertEquals(null, rules.earliestTurnOf(NationId("DEU")))
    }

    @Test
    fun warEntryDoesNotDependOnTheOrderOfItsNations() {
        val sun = DelayedEntry(NationId("SUN"), 5, unlessAttacked = true)
        val usa = DelayedEntry(NationId("USA"), 8, unlessAttacked = false)
        val config = TestRulesets.scaled().config

        val one = config.copy(warEntry = WarEntryRules(listOf(usa, sun)))
        val other = config.copy(warEntry = WarEntryRules(listOf(sun, usa)))

        assertEquals(listOf(sun, usa), one.warEntry.delayed)
        assertEquals(other, one)
        assertEquals(other.hashCode(), one.hashCode())
        assertEquals(emptyList(), one.differencesFrom(other))
    }

    @Test
    fun victoryNeedsARatioOfAtLeastTwo() {
        assertFailsWith<IllegalArgumentException> { VictoryRules(1, AfterLastTurn.DRAW) }
    }

    private companion object {
        val DIE_FACES = (1..6).toList()
    }
}

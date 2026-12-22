package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementWorld
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.AA
import com.jesuslcorominas.mesademando.core.movement.MovementWorld.BB
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.MountainDefense
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TestRulesets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * What changes a combat, with its cause ([Fighter.modifiers]), in the two kinds of rules. The values of each
 * fighter are checked against the rules written out by hand (own factor, mountain, river, combined attack),
 * so they stay what they were before the causes were recorded.
 */
class CombatModifiersTest {
    private val classic = MovementWorld.classic
    private val unit: RulesConfig =
        classic.copy(
            combat = TestRulesets.unitRolls().config.combat,
            mountain = TestRulesets.unitRolls().config.mountain,
        )
    private val presets = listOf(classic, unit)

    private val aaLand1 = MovementWorld.counter(AA, 'L', 1)
    private val aaLand2 = MovementWorld.counter(AA, 'L', 2)
    private val aaAir = MovementWorld.counter(AA, 'A', 1)
    private val bbLand1 = MovementWorld.counter(BB, 'L', 1)
    private val bbNaval = MovementWorld.counter(BB, 'N', 1)

    private fun hex(
        q: Int,
        r: Int,
    ) = HexCoord(q, r)

    private fun battle(
        rules: RulesConfig,
        placed: Map<CounterId, HexCoord>,
        target: HexCoord,
        attackers: List<CounterId>,
    ): Battle {
        val context = MovementWorld.context(rules)
        val state =
            MovementWorld.state(context, placed, Side.AXIS).copy(
                position = TurnPosition(1, Side.AXIS, StandardRuleset.COMBAT),
                rng = RngState.seeded(1),
            )
        val action = GameAction.DeclareCombat(Side.AXIS, listOf(target), attackers)
        return assertIs<CombatPreview.Legal>(Combat.preview(context, state, action)).battle
    }

    private fun assertValues(
        fighter: Fighter,
        factor: Int,
        lossFactor: Int,
        rollBonus: Int,
    ) {
        assertEquals(
            Triple(factor, lossFactor, rollBonus),
            Triple(fighter.factor, fighter.lossFactor, fighter.rollBonus),
            "$fighter",
        )
    }

    @Test
    fun aCombatOnOpenGroundHasNoModifiers() {
        for (rules in presets) {
            val battle = battle(rules, mapOf(aaLand1 to hex(4, 1), bbLand1 to hex(5, 1)), hex(5, 1), listOf(aaLand1))
            val land = rules.combat.factorOf(CounterType.LAND)

            (battle.attackers + battle.defenders).forEach {
                assertTrue(it.modifiers.isEmpty())
                assertValues(it, land, land, 0)
            }
        }
    }

    @Test
    fun aMountainDefenderGetsTheMountainOfTheRules() {
        for (rules in presets) {
            // (6, 2) is a mountain.
            val defender =
                battle(
                    rules,
                    mapOf(aaLand1 to hex(5, 2), bbLand1 to hex(6, 2)),
                    hex(6, 2),
                    listOf(aaLand1),
                ).defenders.single()
            val land = rules.combat.factorOf(CounterType.LAND)
            val defense = rules.mountain.defense

            assertEquals(listOf<CombatModifier>(CombatModifier.Mountain(defense)), defender.modifiers)
            when (defense) {
                is MountainDefense.MultiplyFactor -> assertValues(defender, land * defense.factor, land, 0)
                is MountainDefense.AddToRoll -> assertValues(defender, land, land, defense.bonus)
            }
        }
    }

    @Test
    fun aRiverBetweenTheDefenderAndEveryAttackerAddsItsBonus() {
        for (rules in presets) {
            // The river runs between (1, 0) and (2, 0).
            val defender =
                battle(
                    rules,
                    mapOf(aaLand1 to hex(1, 0), bbLand1 to hex(2, 0)),
                    hex(2, 0),
                    listOf(aaLand1),
                ).defenders.single()
            val land = rules.combat.factorOf(CounterType.LAND)
            val bonus = rules.combat.riverDefenseBonus

            val expected = if (bonus > 0) listOf<CombatModifier>(CombatModifier.River(bonus)) else emptyList()
            assertEquals(expected, defender.modifiers)
            assertValues(defender, land, land, bonus)
        }
    }

    @Test
    fun aRiverOnlyOnOneFlankAddsNothing() {
        for (rules in presets.filter { it.combat.riverDefenseBonus > 0 }) {
            val placed = mapOf(aaLand1 to hex(1, 0), aaLand2 to hex(2, 1), bbLand1 to hex(2, 0))
            val defender = battle(rules, placed, hex(2, 0), listOf(aaLand1, aaLand2)).defenders.single()

            assertTrue(defender.modifiers.isEmpty())
            assertEquals(0, defender.rollBonus)
        }
    }

    @Test
    fun aCombinedAttackUsesItsFixedFactorsOnBothSides() {
        for (rules in presets) {
            val combined = rules.combat.combinedAttack
            val placed = mapOf(aaLand1 to hex(4, 1), aaAir to hex(4, 0), bbLand1 to hex(5, 0))

            val battle = battle(rules, placed, hex(5, 0), listOf(aaLand1, aaAir))

            battle.attackers.forEach {
                assertEquals(listOf<CombatModifier>(CombatModifier.Combined(combined.attackerFactor)), it.modifiers)
                assertValues(it, combined.attackerFactor, combined.attackerFactor, 0)
            }
            val defender = battle.defenders.single()
            assertEquals(listOf<CombatModifier>(CombatModifier.Combined(combined.defenderFactor)), defender.modifiers)
            assertValues(defender, combined.defenderFactor, combined.defenderFactor, 0)
        }
    }

    @Test
    fun aCombinedAttackOnAMountainAppliesTheMountainToTheFixedFactor() {
        for (rules in presets) {
            // Rules that allow it: the mountain then works on the fixed factor of the defender.
            val allowed =
                rules.copy(
                    combat =
                        rules.combat.copy(
                            combinedAttack = rules.combat.combinedAttack.copy(allowedAgainstMountain = true),
                        ),
                )
            val combined = allowed.combat.combinedAttack
            val defense = allowed.mountain.defense
            // (6, 2) is a mountain.
            val placed = mapOf(aaLand1 to hex(5, 2), aaAir to hex(6, 1), bbLand1 to hex(6, 2))

            val battle = battle(allowed, placed, hex(6, 2), listOf(aaLand1, aaAir))

            battle.attackers.forEach {
                assertValues(it, combined.attackerFactor, combined.attackerFactor, 0)
            }
            val defender = battle.defenders.single()
            assertEquals(
                listOf(CombatModifier.Combined(combined.defenderFactor), CombatModifier.Mountain(defense)),
                defender.modifiers,
            )
            val fixed = combined.defenderFactor
            when (defense) {
                is MountainDefense.MultiplyFactor -> assertValues(defender, fixed * defense.factor, fixed, 0)
                is MountainDefense.AddToRoll -> assertValues(defender, fixed, fixed, defense.bonus)
            }
        }
    }

    @Test
    fun aCombinedAttackAcrossARiverGivesTheDefenderTheRiverOnTopOfTheFixedFactor() {
        for (rules in presets) {
            val combined = rules.combat.combinedAttack
            val bonus = rules.combat.riverDefenseBonus
            // The river runs between (1, 0) and (2, 0); the plane at (2, 1) has no river between, and planes do
            // not count for it.
            val placed = mapOf(aaLand1 to hex(1, 0), aaAir to hex(2, 1), bbLand1 to hex(2, 0))

            val battle = battle(rules, placed, hex(2, 0), listOf(aaLand1, aaAir))

            battle.attackers.forEach {
                assertEquals(listOf<CombatModifier>(CombatModifier.Combined(combined.attackerFactor)), it.modifiers)
                assertValues(it, combined.attackerFactor, combined.attackerFactor, 0)
            }
            val defender = battle.defenders.single()
            val river = if (bonus > 0) listOf(CombatModifier.River(bonus)) else emptyList()
            assertEquals(listOf(CombatModifier.Combined(combined.defenderFactor)) + river, defender.modifiers)
            assertValues(defender, combined.defenderFactor, combined.defenderFactor, bonus)
        }
    }

    @Test
    fun aNavalDefenderOfACombinedAttackUsesTheNavalFactor() {
        for (rules in presets) {
            val combined = rules.combat.combinedAttack
            val placed = mapOf(aaLand1 to hex(5, 2), aaAir to hex(6, 2), bbNaval to hex(5, 3))

            val defender = battle(rules, placed, hex(5, 3), listOf(aaLand1, aaAir)).defenders.single()

            assertEquals(
                listOf<CombatModifier>(CombatModifier.Combined(combined.navalDefenderFactor)),
                defender.modifiers,
            )
            assertValues(defender, combined.navalDefenderFactor, combined.navalDefenderFactor, 0)
        }
    }
}

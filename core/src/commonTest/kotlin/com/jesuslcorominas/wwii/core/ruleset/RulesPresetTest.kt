package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.catalog.CounterType
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Every value that differs between presets, checked preset by preset against an expected table. */
class RulesPresetTest {
    private data class Expected(
        val combatFactors: List<Int>,
        val system: CombatSystem,
        val combined: List<Int?>,
        val riverDefenseBonus: Int,
        val multipleZones: MultipleZonesRule,
        val loser: LoserOutcome,
        val mountain: MountainRules,
        val passOver: PassOverRule,
        val navalCapacity: Int,
        val embarkCost: EmbarkCost,
        val straitBridge: StraitBridge?,
        val ordersByTurn: Map<Int, List<Side>>,
        val initiativeTurns: Set<Int>,
        val cityCapture: CityCaptureRule,
        val cityConditions: Int,
        val specials: SpecialSelection,
        val ussrEntry: Int,
    )

    private val expected =
        mapOf(
            RulesPreset.CLASSIC to
                Expected(
                    combatFactors = listOf(1, 1, 1),
                    system = CombatSystem.ScaledDie(listOf(2, 3, 3, 4, 4, 5), 2),
                    combined = listOf(3, 2, 2, null),
                    riverDefenseBonus = 0,
                    multipleZones = MultipleZonesRule.CHOOSE_ONE,
                    loser = LoserOutcome.Eliminated,
                    mountain = MountainRules(MountainMovement.PenaltyWhenCrossed(1), MountainDefense.MultiplyFactor(2)),
                    passOver = PassOverRule.Never,
                    navalCapacity = 1,
                    embarkCost = EmbarkCost.Points(1, 1),
                    straitBridge = null,
                    ordersByTurn = (1..18).associateWith { AXIS_FIRST },
                    initiativeTurns = emptySet(),
                    cityCapture = CityCaptureRule.OCCUPIED_OR_ENCIRCLED,
                    cityConditions = 0,
                    specials = SpecialSelection.None,
                    ussrEntry = 5,
                ),
            RulesPreset.ADVANCED to
                Expected(
                    combatFactors = listOf(5, 6, 5),
                    system = CombatSystem.UnitRolls((0..9).toList()),
                    combined = listOf(7, 5, 6, 8),
                    riverDefenseBonus = 1,
                    multipleZones = MultipleZonesRule.ALL_ENGAGED,
                    loser = LoserOutcome.Retreat(winnerMayAdvance = true, friendlyStandCheck = true),
                    mountain = MountainRules(MountainMovement.CostPerHex(2), MountainDefense.AddToRoll(1)),
                    passOver = PassOverRule.OwnSurface(1),
                    navalCapacity = 2,
                    embarkCost = EmbarkCost.WholeMovement,
                    straitBridge = StraitBridge(2, 1),
                    ordersByTurn =
                        (1..18).associateWith {
                            if (it >= 13) listOf(Side.USSR, Side.WESTERN_ALLIES, Side.AXIS) else AXIS_FIRST
                        },
                    initiativeTurns = (8..12).toSet(),
                    cityCapture = CityCaptureRule.OCCUPIED_AT_END_OF_TURN,
                    cityConditions = 2,
                    specials = SpecialSelection.All,
                    ussrEntry = 6,
                ),
        )

    @Test
    fun everyPresetHasItsExpectedValues() {
        for ((preset, e) in expected) {
            val config = preset.config
            val c = config.combat
            assertEquals(e.combatFactors, CounterType.entries.map(c::factorOf), "$preset combat factors")
            assertEquals(e.system, c.system, "$preset combat system")
            val combined = c.combinedAttack
            assertEquals(
                e.combined,
                listOf(
                    combined.attackerFactor,
                    combined.defenderFactor,
                    combined.navalDefenderFactor,
                    combined.bothAttackersLostFrom,
                ),
                "$preset combined attack",
            )
            assertFalse(combined.allowedAgainstMountain, "$preset combined attack against mountain")
            assertEquals(e.riverDefenseBonus, c.riverDefenseBonus, "$preset river bonus")
            assertEquals(e.multipleZones, c.multipleZones, "$preset multiple zones")
            assertEquals(e.loser, c.loser, "$preset loser")
            assertEquals(e.mountain, config.mountain, "$preset mountain")
            assertEquals(e.passOver, config.passOver, "$preset pass over")
            assertEquals(e.navalCapacity, config.transport.navalCapacity, "$preset naval capacity")
            assertEquals(1, config.transport.airCapacity, "$preset air capacity")
            assertEquals(e.embarkCost, config.transport.embarkCost, "$preset embark cost")
            assertEquals(e.straitBridge, config.transport.straitBridge, "$preset strait bridge")
            for ((turn, order) in e.ordersByTurn) {
                val rule = config.turnOrder.ruleFor(turn)
                assertEquals(order, rule.sides, "$preset order of turn $turn")
                assertEquals(turn in e.initiativeTurns, rule is TurnOrderRule.Initiative, "$preset initiative in $turn")
            }
            assertEquals(e.cityCapture, config.cityCapture, "$preset city capture")
            assertEquals(e.cityConditions, config.cityVictory.conditions.size, "$preset city conditions")
            assertEquals(e.specials, config.specials, "$preset specials")
            assertEquals(e.ussrEntry, config.warEntry.earliestTurnOf(NationId("SUN")), "$preset USSR entry")
        }
    }

    @Test
    fun presetsShareMovementAndVictory() {
        for (preset in RulesPreset.entries) {
            val config = preset.config
            assertEquals(listOf(5, 8, 12), CounterType.entries.map(config.movement::factorOf), "$preset movement")
            assertEquals(1, config.movement.riverCrossingCost)
            assertEquals(3, config.victory.forceRatio)
            assertEquals(AfterLastTurn.DRAW, config.victory.afterLastTurn, "$preset draws by default")
            assertEquals(null, config.warEntry.earliestTurnOf(NationId("DEU")))
        }
    }

    @Test
    fun advancedCityVictoryUsesTheObjectiveCities() {
        val (holdAll, atEnd) = RulesPreset.ADVANCED.config.cityVictory.conditions
        assertEquals(10, (holdAll as CityVictoryCondition.HoldAll).cities.size)
        atEnd as CityVictoryCondition.HoldAtLeastAtEnd
        assertEquals(36, atEnd.cities.size)
        assertEquals(20, atEnd.minimum)
        assertTrue(atEnd.cities.containsAll(holdAll.cities))
        assertTrue(CityId("kursk") in atEnd.cities)
    }

    @Test
    fun everyBlockDiffersBetweenThePresets() {
        for (block in RuleBlock.entries) {
            assertNotEquals(
                block.valueIn(RulesPreset.CLASSIC.config),
                block.valueIn(RulesPreset.ADVANCED.config),
                "$block",
            )
        }
    }

    @Test
    fun anOptionChangesOnlyItsBlock() {
        for (base in RulesPreset.entries) {
            val other = RulesPreset.entries.single { it != base }
            for (block in RuleBlock.entries) {
                val mixed = RulesPreset.build(base, mapOf(block to other))
                for (b in RuleBlock.entries) {
                    val source = if (b == block) other else base
                    assertEquals(b.valueIn(source.config), b.valueIn(mixed), "$base with $block from $other: $b")
                }
                assertEquals(base.config.movement, mixed.movement)
                assertEquals(base.config.victory, mixed.victory)
            }
        }
    }

    @Test
    fun buildWithoutOptionsIsThePreset() {
        for (preset in RulesPreset.entries) {
            assertEquals(preset.config, RulesPreset.build(preset))
            assertEquals(preset.config, RulesPreset.build(preset, mapOf(RuleBlock.COMBAT to preset)))
        }
    }

    @Test
    fun keepPlayingIsAnOption() {
        for (preset in RulesPreset.entries) {
            val config = RulesPreset.build(preset, afterLastTurn = AfterLastTurn.KEEP_PLAYING)
            assertEquals(AfterLastTurn.KEEP_PLAYING, config.victory.afterLastTurn)
            assertEquals(preset.config.copy(victory = config.victory), config)
        }
    }

    @Test
    fun describeRecognisesPresetsAndOptions() {
        for (preset in RulesPreset.entries) {
            val plain = RulesPreset.describe(preset.config)
            assertEquals(preset, plain.base)
            assertTrue(plain.isPlainPreset)
            assertEquals(preset.id, plain.label)
        }
        val mixed =
            RulesPreset.build(
                RulesPreset.CLASSIC,
                mapOf(RuleBlock.TRANSPORT to RulesPreset.ADVANCED, RuleBlock.PASS_OVER to RulesPreset.ADVANCED),
                AfterLastTurn.KEEP_PLAYING,
            )
        val description = RulesPreset.describe(mixed)
        assertEquals(RulesPreset.CLASSIC, description.base)
        assertEquals(
            mapOf(RuleBlock.PASS_OVER to RulesPreset.ADVANCED, RuleBlock.TRANSPORT to RulesPreset.ADVANCED),
            description.changedBlocks,
        )
        assertEquals("classic+pass_over:advanced+transport:advanced+keep_playing", description.label)
    }

    @Test
    fun describeMarksValuesThatMatchNoPreset() {
        val custom = RulesPreset.ADVANCED.config.copy(passOver = PassOverRule.OwnSurface(3))
        val description = RulesPreset.describe(custom)
        assertEquals(RulesPreset.ADVANCED, description.base)
        assertEquals(mapOf(RuleBlock.PASS_OVER to null), description.changedBlocks)
        assertEquals("advanced+pass_over:custom", description.label)
        val otherMovement = RulesPreset.CLASSIC.config.copy(movement = MovementRules(FACTORS, 2))
        assertFalse(RulesPreset.describe(otherMovement).isPlainPreset)
        assertEquals("classic+custom", RulesPreset.describe(otherMovement).label)
    }

    @Test
    fun presetsAreFoundById() {
        assertEquals(RulesPreset.CLASSIC, RulesPreset.fromId("classic"))
        assertEquals(RulesPreset.ADVANCED, RulesPreset.fromId("advanced"))
        assertEquals(null, RulesPreset.fromId("other"))
    }

    private companion object {
        val AXIS_FIRST = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES)
        val FACTORS = mapOf(CounterType.LAND to 5, CounterType.NAVAL to 8, CounterType.AIR to 12)
    }
}

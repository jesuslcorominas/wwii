package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Loose options by block, `build`, `describe` and the differences between configs, over any presets. */
class RulesBlocksTest {
    private val scaled = TestRulesets.scaled()
    private val unitRolls = TestRulesets.unitRolls()
    private val presets = listOf(scaled, unitRolls)

    @Test
    fun everyBlockDiffersBetweenTheTestPresets() {
        for (block in RuleBlock.entries) {
            assertNotEquals(block.valueIn(scaled.config), block.valueIn(unitRolls.config), "$block")
        }
    }

    @Test
    fun anOptionChangesOnlyItsBlock() {
        for (base in presets) {
            val other = presets.single { it != base }
            for (block in RuleBlock.entries) {
                val mixed = base.build(mapOf(block to other))
                for (b in RuleBlock.entries) {
                    val source = if (b == block) other else base
                    assertEquals(
                        b.valueIn(source.config),
                        b.valueIn(mixed),
                        "${base.id} with $block from ${other.id}: $b",
                    )
                }
                assertEquals(base.config.movement, mixed.movement)
                assertEquals(base.config.victory, mixed.victory)
                assertEquals(base.config.withBlock(block, other.config), mixed)
            }
        }
    }

    @Test
    fun buildWithoutOptionsIsThePreset() {
        for (preset in presets) {
            assertEquals(preset.config, preset.build())
            assertEquals(preset.config, preset.build(mapOf(RuleBlock.COMBAT to preset)))
        }
    }

    @Test
    fun theGameEndsInADrawUnlessKeepPlayingIsChosen() {
        for (preset in presets) {
            assertEquals(AfterLastTurn.DRAW, preset.build().victory.afterLastTurn, preset.id)
            val config = preset.build(afterLastTurn = AfterLastTurn.KEEP_PLAYING)
            assertEquals(AfterLastTurn.KEEP_PLAYING, config.victory.afterLastTurn, preset.id)
            assertEquals(preset.config.copy(victory = config.victory), config, preset.id)
        }
    }

    @Test
    fun describeRecognisesPresetsAndOptions() {
        for (preset in presets) {
            val plain = RulesDescription.of(preset.config, presets)
            assertEquals(preset, plain.base)
            assertTrue(plain.isPlainPreset)
            assertEquals(preset.id, plain.label)
        }
        val mixed =
            scaled.build(
                mapOf(RuleBlock.TRANSPORT to unitRolls, RuleBlock.PASS_OVER to unitRolls),
                AfterLastTurn.KEEP_PLAYING,
            )
        val description = RulesDescription.of(mixed, presets)
        assertEquals(scaled, description.base)
        assertEquals(
            mapOf(RuleBlock.PASS_OVER to unitRolls, RuleBlock.TRANSPORT to unitRolls),
            description.changedBlocks,
        )
        assertEquals("test-scaled+pass_over:test-unit-rolls+transport:test-unit-rolls+keep_playing", description.label)
    }

    @Test
    fun describePresetsThatShareABlock() {
        // A third preset that takes the mountain of the scaled one and everything else from the unit rolls one.
        val mixed = RulesPreset("test-mixed", "Mixed", unitRolls.build(mapOf(RuleBlock.MOUNTAIN to scaled)))

        val againstScaled = RulesDescription.of(mixed.config, listOf(scaled, mixed))
        assertEquals(mixed, againstScaled.base)
        assertTrue(againstScaled.isPlainPreset)
        assertEquals("test-mixed", againstScaled.label)

        val againstAll = RulesDescription.of(mixed.config, listOf(scaled, unitRolls, mixed))
        assertEquals(mixed, againstAll.base)
        assertTrue(againstAll.isPlainPreset)

        val withTransport = mixed.build(mapOf(RuleBlock.TRANSPORT to scaled))
        val changed = RulesDescription.of(withTransport, listOf(scaled, mixed))
        assertEquals(mixed, changed.base)
        assertEquals(mapOf(RuleBlock.TRANSPORT to scaled), changed.changedBlocks)
        assertEquals("test-mixed+transport:test-scaled", changed.label)
    }

    @Test
    fun describeMarksValuesThatMatchNoPreset() {
        val custom = unitRolls.config.copy(passOver = PassOverRule.OwnSurface(3))
        val description = RulesDescription.of(custom, presets)
        assertEquals(unitRolls, description.base)
        assertEquals(mapOf(RuleBlock.PASS_OVER to null), description.changedBlocks)
        assertEquals("test-unit-rolls+pass_over:custom", description.label)

        val otherMovement = scaled.config.copy(movement = MovementRules(FACTORS, 2))
        assertFalse(RulesDescription.of(otherMovement, presets).isPlainPreset)
        assertEquals("test-scaled+custom", RulesDescription.of(otherMovement, presets).label)
    }

    @Test
    fun describeNeedsPresets() {
        assertFailsWith<IllegalArgumentException> { RulesDescription.of(scaled.config, emptyList()) }
    }

    @Test
    fun differencesNameTheChangedParts() {
        assertEquals(emptyList(), scaled.config.differencesFrom(scaled.config))
        assertEquals(
            listOf("transport"),
            scaled.build(mapOf(RuleBlock.TRANSPORT to unitRolls)).differencesFrom(scaled.config),
        )
        assertEquals(
            listOf("movement", "victory", "combat"),
            scaled.config
                .copy(
                    movement = MovementRules(FACTORS, 2),
                    victory = VictoryRules(4, AfterLastTurn.DRAW),
                    combat = unitRolls.config.combat,
                ).differencesFrom(scaled.config),
        )
        assertEquals(RuleBlock.entries.map { it.name.lowercase() }, unitRolls.config.differencesFrom(scaled.config))
    }

    @Test
    fun presetsNeedAnIdAndAName() {
        assertFailsWith<IllegalArgumentException> { RulesPreset(" ", "Name", scaled.config) }
        assertFailsWith<IllegalArgumentException> { RulesPreset("id", "", scaled.config) }
    }

    private companion object {
        val FACTORS = mapOf(CounterType.LAND to 5, CounterType.NAVAL to 8, CounterType.AIR to 12)
    }
}

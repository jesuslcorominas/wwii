package com.jesuslcorominas.mesademando.ui.rulebook

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.CombatSystem
import com.jesuslcorominas.mesademando.core.ruleset.MountainMovement
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_factors
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_scaled_die
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_unit_rolls
import com.jesuslcorominas.mesademando.ui.resources.rb_move_allowance
import com.jesuslcorominas.mesademando.ui.resources.rb_move_mountain_cost
import com.jesuslcorominas.mesademando.ui.resources.rb_move_mountain_penalty
import com.jesuslcorominas.mesademando.ui.resources.rb_turn_campaign
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_cities_none
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_hold_at_end
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_hold_at_end_sides
import org.jetbrains.compose.resources.StringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RulebookTest {
    private val campaign: PlayableSetup = GameLibrary.of(TestData.documents()).setups.first()
    private val presets = campaign.presets.map { it.config }

    private fun chapters(
        config: RulesConfig,
        compared: List<RulesConfig> = presets,
    ): List<RuleChapter> =
        Rulebook.chapters(RulebookSource(config, compared, campaign.map, campaign.catalog, campaign.setup))

    private fun List<RuleChapter>.sectionOf(text: StringResource): RuleSection? =
        flatMap { it.sections }.firstOrNull { it.text == text }

    private fun numbers(section: RuleSection?): List<Int> =
        section
            ?.args
            .orEmpty()
            .filterIsInstance<RuleArg.Number>()
            .map { it.value }

    @Test
    fun theRulebookHasItsNineChaptersInOrder() {
        val chapters = chapters(presets.first())

        assertEquals(ChapterId.entries, chapters.map { it.id })
        assertTrue(chapters.all { it.sections.isNotEmpty() })
    }

    @Test
    fun cityGoalsNameTheirSidesAndAMajorityWithoutSidesIsWrittenAsBefore() {
        val advanced =
            presets.single { config ->
                config.cityVictory.conditions.any { it is CityVictoryCondition.HoldAll }
            }
        val goals =
            chapters(advanced)
                .flatMap { it.sections }
                .filter { it.text == Res.string.rb_victory_hold_at_end_sides }
        assertEquals(
            listOf(listOf(Side.WESTERN_ALLIES, Side.USSR), listOf(Side.AXIS)),
            goals.map { section ->
                section.args
                    .filterIsInstance<RuleArg.Sides>()
                    .single()
                    .sides
            },
        )
        val conditions = advanced.cityVictory.conditions.filterIsInstance<CityVictoryCondition.HoldAtLeastAtEnd>()
        assertEquals(conditions.map { listOf(it.minimum, it.cities.size) }, goals.map(::numbers))

        val classic = presets.single { it != advanced }
        val chapters = chapters(classic)
        assertEquals(listOf(9, 22), numbers(chapters.sectionOf(Res.string.rb_victory_hold_at_end)))
        assertEquals(null, chapters.sectionOf(Res.string.rb_victory_cities_none))
        assertEquals(null, chapters.sectionOf(Res.string.rb_victory_hold_at_end_sides))
    }

    @Test
    fun everyPresetOfTheDataHasTwoPresetsToCompare() {
        assertTrue(presets.size >= 2, "The campaign should offer at least two presets")
    }

    @Test
    fun theFiguresComeFromTheConfig() {
        for (config in presets) {
            val chapters = chapters(config)

            assertEquals(
                CounterType.entries.map(config.combat::factorOf),
                numbers(chapters.sectionOf(Res.string.rb_combat_factors)),
            )
            assertEquals(listOf(campaign.setup.turnCount), numbers(chapters.sectionOf(Res.string.rb_turn_campaign)))
        }
    }

    @Test
    fun anInventedConfigShowsItsOwnFigures() {
        val base = presets.first()
        val invented =
            base.copy(
                movement =
                    base.movement.copy(
                        factors =
                            mapOf(
                                CounterType.LAND to 4,
                                CounterType.NAVAL to 9,
                                CounterType.AIR to 15,
                            ),
                    ),
                mountain = base.mountain.copy(movement = MountainMovement.CostPerHex(3)),
            )

        val chapters = chapters(invented)

        assertEquals(listOf(4, 9, 15), numbers(chapters.sectionOf(Res.string.rb_move_allowance)))
        assertEquals(listOf(3), numbers(chapters.sectionOf(Res.string.rb_move_mountain_cost)))
        assertEquals(null, chapters.sectionOf(Res.string.rb_move_mountain_penalty))
    }

    @Test
    fun aRuleWithVariantsIsWrittenByTheKindOfVariant() {
        for (config in presets) {
            val chapters = chapters(config)
            val scaled = chapters.sectionOf(Res.string.rb_combat_scaled_die) != null
            val unitRolls = chapters.sectionOf(Res.string.rb_combat_unit_rolls) != null

            assertEquals(config.combat.system is CombatSystem.ScaledDie, scaled)
            assertEquals(config.combat.system is CombatSystem.UnitRolls, unitRolls)
        }
    }

    @Test
    fun sectionsAreMarkedWhereThePresetsDiffer() {
        val chapters = chapters(presets.first())
        val factorsDiffer = presets.map { it.combat.factors }.distinct().size > 1
        val allowanceDiffers = presets.map { it.movement.factors }.distinct().size > 1

        assertEquals(factorsDiffer, chapters.sectionOf(Res.string.rb_combat_factors)!!.varies)
        assertEquals(allowanceDiffers, chapters.sectionOf(Res.string.rb_move_allowance)!!.varies)
        assertTrue(chapters.any { it.varies })
        assertFalse(chapters.sectionOf(Res.string.rb_turn_campaign)!!.varies)
    }

    @Test
    fun withASinglePresetNothingIsMarked() {
        val config = presets.first()

        val chapters = chapters(config, listOf(config))

        assertFalse(chapters.any { it.varies })
    }

    @Test
    fun anInventedPresetMarksWhatItChanges() {
        val base = presets.first()
        val other = base.copy(movement = base.movement.copy(riverCrossingCost = base.movement.riverCrossingCost + 1))

        val chapters = chapters(base, listOf(base, other))

        assertTrue(chapters.sectionOf(Res.string.rb_move_allowance)!!.varies.not())
        val marked = chapters.flatMap { it.sections }.filter { it.varies }
        assertEquals(1, marked.size)
        assertNotEquals(Res.string.rb_move_allowance, marked.single().text)
    }
}

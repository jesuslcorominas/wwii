package com.jesuslcorominas.mesademando.ui.rulebook

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.CityCaptureRule
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.CombatSystem
import com.jesuslcorominas.mesademando.core.ruleset.EmbarkCost
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeTieBreak
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import com.jesuslcorominas.mesademando.core.ruleset.MountainDefense
import com.jesuslcorominas.mesademando.core.ruleset.MountainMovement
import com.jesuslcorominas.mesademando.core.ruleset.MultipleZonesRule
import com.jesuslcorominas.mesademando.core.ruleset.PassOverRule
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.SpecialSelection
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.components.cityName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_combat
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_conquest
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_map
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_movement
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_reinforcements
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_sides
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_transport
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_turn
import com.jesuslcorominas.mesademando.ui.resources.rb_chapter_victory
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_combined
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_combined_both_lost
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_combined_no_mountain
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_factors
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_loser_eliminated
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_loser_retreat
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_mountain_add
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_mountain_multiply
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_once
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_retreat_advance
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_retreat_stand_check
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_river
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_river_none
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_scaled_die
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_scaled_limit
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_scaled_no_limit
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_targets
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_unit_rolls
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_unit_rolls_reach
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_war
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_zones_all
import com.jesuslcorominas.mesademando.ui.resources.rb_combat_zones_one
import com.jesuslcorominas.mesademando.ui.resources.rb_conquest_encircled
import com.jesuslcorominas.mesademando.ui.resources.rb_conquest_nation
import com.jesuslcorominas.mesademando.ui.resources.rb_conquest_occupied_only
import com.jesuslcorominas.mesademando.ui.resources.rb_conquest_surrender
import com.jesuslcorominas.mesademando.ui.resources.rb_conquest_territory
import com.jesuslcorominas.mesademando.ui.resources.rb_conquest_when
import com.jesuslcorominas.mesademando.ui.resources.rb_map_cities
import com.jesuslcorominas.mesademando.ui.resources.rb_map_counters
import com.jesuslcorominas.mesademando.ui.resources.rb_map_features
import com.jesuslcorominas.mesademando.ui.resources.rb_map_hexes
import com.jesuslcorominas.mesademando.ui.resources.rb_map_one_per_hex
import com.jesuslcorominas.mesademando.ui.resources.rb_move_allowance
import com.jesuslcorominas.mesademando.ui.resources.rb_move_foreign_counters
import com.jesuslcorominas.mesademando.ui.resources.rb_move_mountain_cost
import com.jesuslcorominas.mesademando.ui.resources.rb_move_mountain_penalty
import com.jesuslcorominas.mesademando.ui.resources.rb_move_pass_never
import com.jesuslcorominas.mesademando.ui.resources.rb_move_pass_own
import com.jesuslcorominas.mesademando.ui.resources.rb_move_river
import com.jesuslcorominas.mesademando.ui.resources.rb_move_river_free
import com.jesuslcorominas.mesademando.ui.resources.rb_move_strait
import com.jesuslcorominas.mesademando.ui.resources.rb_move_terrain
import com.jesuslcorominas.mesademando.ui.resources.rb_move_territory
import com.jesuslcorominas.mesademando.ui.resources.rb_move_zone
import com.jesuslcorominas.mesademando.ui.resources.rb_reinf_invaded
import com.jesuslcorominas.mesademando.ui.resources.rb_reinf_lost
import com.jesuslcorominas.mesademando.ui.resources.rb_reinf_place
import com.jesuslcorominas.mesademando.ui.resources.rb_reinf_specials_all
import com.jesuslcorominas.mesademando.ui.resources.rb_reinf_specials_none
import com.jesuslcorominas.mesademando.ui.resources.rb_reinf_specials_some
import com.jesuslcorominas.mesademando.ui.resources.rb_sides_coalitions
import com.jesuslcorominas.mesademando.ui.resources.rb_sides_neutrals
import com.jesuslcorominas.mesademando.ui.resources.rb_sides_play
import com.jesuslcorominas.mesademando.ui.resources.rb_transport_bridge
import com.jesuslcorominas.mesademando.ui.resources.rb_transport_bridge_none
import com.jesuslcorominas.mesademando.ui.resources.rb_transport_capacity
import com.jesuslcorominas.mesademando.ui.resources.rb_transport_embark_points
import com.jesuslcorominas.mesademando.ui.resources.rb_transport_embark_whole
import com.jesuslcorominas.mesademando.ui.resources.rb_transport_travel
import com.jesuslcorominas.mesademando.ui.resources.rb_transport_where
import com.jesuslcorominas.mesademando.ui.resources.rb_turn_campaign
import com.jesuslcorominas.mesademando.ui.resources.rb_turn_fixed
import com.jesuslcorominas.mesademando.ui.resources.rb_turn_initiative_reverse
import com.jesuslcorominas.mesademando.ui.resources.rb_turn_phases
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_after_draw
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_after_keep_playing
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_annihilation
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_cities_none
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_hold_all
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_hold_at_end
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_hold_at_end_sides
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_priority
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_ratio
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_surrender
import com.jesuslcorominas.mesademando.ui.resources.rb_victory_when
import com.jesuslcorominas.mesademando.ui.resources.rb_war_delayed_attackable
import com.jesuslcorominas.mesademando.ui.resources.rb_war_delayed_protected
import com.jesuslcorominas.mesademando.ui.resources.rb_war_none_delayed
import org.jetbrains.compose.resources.StringResource

/** The chapters of the rulebook, in reading order (mock `Tutorial`). */
enum class ChapterId {
    SIDES,
    MAP,
    TURN,
    MOVEMENT,
    COMBAT,
    TRANSPORT,
    CONQUEST,
    REINFORCEMENTS,
    VICTORY,
    ;

    val title: StringResource
        get() =
            when (this) {
                SIDES -> Res.string.rb_chapter_sides
                MAP -> Res.string.rb_chapter_map
                TURN -> Res.string.rb_chapter_turn
                MOVEMENT -> Res.string.rb_chapter_movement
                COMBAT -> Res.string.rb_chapter_combat
                TRANSPORT -> Res.string.rb_chapter_transport
                CONQUEST -> Res.string.rb_chapter_conquest
                REINFORCEMENTS -> Res.string.rb_chapter_reinforcements
                VICTORY -> Res.string.rb_chapter_victory
            }
}

/** A value put into the text of a section. Lists and sides are written out in the language of the interface. */
sealed interface RuleArg {
    data class Number(
        val value: Int,
    ) : RuleArg

    /** A name from the data (a nation, a city), shown as it is. */
    data class Name(
        val value: String,
    ) : RuleArg

    data class Sides(
        val sides: List<Side>,
    ) : RuleArg

    /** Sides as the owners of something: «del Eje». */
    data class OfSides(
        val sides: List<Side>,
    ) : RuleArg

    /** Numbers written as a list, such as the faces of a die. */
    data class Values(
        val values: List<Int>,
    ) : RuleArg

    /** Names from the data written as a list. */
    data class Names(
        val names: List<String>,
    ) : RuleArg
}

/**
 * One paragraph of the rulebook: its [text] with [args], and whether the part of the rules it explains
 * changes between the presets of the campaign ([varies]).
 */
data class RuleSection(
    val text: StringResource,
    val args: List<RuleArg> = emptyList(),
    val varies: Boolean = false,
)

data class RuleChapter(
    val id: ChapterId,
    val sections: List<RuleSection>,
) {
    /** Whether some section of the chapter changes between presets. */
    val varies: Boolean get() = sections.any { it.varies }
}

/**
 * What the rulebook is written from: the [config] being read (a preset or the rules of a game), the
 * [presets] of the campaign it is compared with, and the data the figures and names come from.
 */
class RulebookSource(
    val config: RulesConfig,
    val presets: List<RulesConfig>,
    val map: HexMap,
    val catalog: NationCatalog,
    val setup: GameSetup,
)

/**
 * The rulebook of the game, written from the rules themselves: every figure comes from the config, a rule
 * with variants picks its text by the kind of variant, and a section is marked when its part of the rules
 * differs among the presets. Nothing here asks which preset is being read.
 */
object Rulebook {
    fun chapters(source: RulebookSource): List<RuleChapter> = Writer(source).chapters()

    private class Writer(
        private val source: RulebookSource,
    ) {
        private val config = source.config

        /** A section that explains [part] of the rules: marked when [part] differs among the presets. */
        private fun section(
            text: StringResource,
            vararg args: RuleArg,
            part: ((RulesConfig) -> Any?)? = null,
        ): RuleSection {
            val varies =
                part != null &&
                    source.presets
                        .map(part)
                        .distinct()
                        .size > 1
            return RuleSection(text, args.toList(), varies)
        }

        private fun number(value: Int) = RuleArg.Number(value)

        fun chapters(): List<RuleChapter> =
            listOf(
                RuleChapter(ChapterId.SIDES, sides()),
                RuleChapter(ChapterId.MAP, map()),
                RuleChapter(ChapterId.TURN, turn()),
                RuleChapter(ChapterId.MOVEMENT, movement()),
                RuleChapter(ChapterId.COMBAT, combat()),
                RuleChapter(ChapterId.TRANSPORT, transport()),
                RuleChapter(ChapterId.CONQUEST, conquest()),
                RuleChapter(ChapterId.REINFORCEMENTS, reinforcements()),
                RuleChapter(ChapterId.VICTORY, victory()),
            )

        private fun sides(): List<RuleSection> {
            val playing =
                source.catalog.nations
                    .map { it.initialSide }
                    .filter { it != Side.NEUTRAL }
                    .distinct()
            return listOf(
                section(Res.string.rb_sides_play, RuleArg.Sides(playing)),
                section(Res.string.rb_sides_coalitions),
                section(Res.string.rb_sides_neutrals),
            )
        }

        private fun map(): List<RuleSection> {
            val cities = source.map.hexes.count { it.city != null }
            return listOf(
                section(Res.string.rb_map_hexes),
                section(Res.string.rb_map_features),
                section(Res.string.rb_map_cities, number(cities)),
                section(Res.string.rb_map_counters),
                section(Res.string.rb_map_one_per_hex),
            )
        }

        private fun turn(): List<RuleSection> {
            val order =
                config.turnOrder.segments.map { segment ->
                    when (val rule = segment.rule) {
                        is TurnOrderRule.Fixed ->
                            section(
                                Res.string.rb_turn_fixed,
                                number(segment.fromTurn),
                                RuleArg.Sides(rule.sides),
                                part = { it.turnOrder },
                            )
                        is TurnOrderRule.Initiative ->
                            when (rule.tieBreak) {
                                InitiativeTieBreak.REVERSE_PREVIOUS_ORDER ->
                                    section(
                                        Res.string.rb_turn_initiative_reverse,
                                        number(segment.fromTurn),
                                        RuleArg.Sides(rule.sides),
                                        RuleArg.Values(rule.faces),
                                        part = { it.turnOrder },
                                    )
                            }
                    }
                }
            return listOf(
                section(Res.string.rb_turn_campaign, number(source.setup.turnCount)),
                section(Res.string.rb_turn_phases),
            ) + order
        }

        private fun movement(): List<RuleSection> {
            val movement = config.movement
            val river =
                if (movement.riverCrossingCost > 0) {
                    section(
                        Res.string.rb_move_river,
                        number(movement.riverCrossingCost),
                        part = { it.movement.riverCrossingCost },
                    )
                } else {
                    section(Res.string.rb_move_river_free, part = { it.movement.riverCrossingCost })
                }
            val mountain =
                when (val rule = config.mountain.movement) {
                    is MountainMovement.PenaltyWhenCrossed ->
                        section(
                            Res.string.rb_move_mountain_penalty,
                            number(rule.points),
                            part = { it.mountain.movement },
                        )
                    is MountainMovement.CostPerHex ->
                        section(Res.string.rb_move_mountain_cost, number(rule.cost), part = { it.mountain.movement })
                }
            val passOver =
                when (val rule = config.passOver) {
                    PassOverRule.Never -> section(Res.string.rb_move_pass_never, part = { it.passOver })
                    is PassOverRule.OwnSurface ->
                        section(Res.string.rb_move_pass_own, number(rule.extraCost), part = { it.passOver })
                }
            return listOf(
                section(
                    Res.string.rb_move_allowance,
                    number(movement.factorOf(CounterType.LAND)),
                    number(movement.factorOf(CounterType.NAVAL)),
                    number(movement.factorOf(CounterType.AIR)),
                    part = { it.movement.factors },
                ),
                section(Res.string.rb_move_terrain),
                river,
                mountain,
                passOver,
                section(Res.string.rb_move_foreign_counters),
                section(Res.string.rb_move_zone),
                section(Res.string.rb_move_territory),
                section(Res.string.rb_move_strait),
            )
        }

        private fun combat(): List<RuleSection> {
            val combat = config.combat
            val result = mutableListOf<RuleSection>()
            result += section(Res.string.rb_combat_once)
            result += section(Res.string.rb_combat_targets)
            result +=
                section(
                    Res.string.rb_combat_factors,
                    number(combat.factorOf(CounterType.LAND)),
                    number(combat.factorOf(CounterType.NAVAL)),
                    number(combat.factorOf(CounterType.AIR)),
                    part = { it.combat.factors },
                )
            val system: (RulesConfig) -> Any = { it.combat.system }
            when (val rule = combat.system) {
                is CombatSystem.ScaledDie -> {
                    result += section(Res.string.rb_combat_scaled_die, RuleArg.Values(rule.faces), part = system)
                    result +=
                        rule.maxCountersPerSide?.let {
                            section(Res.string.rb_combat_scaled_limit, number(it), part = system)
                        } ?: section(Res.string.rb_combat_scaled_no_limit, part = system)
                }
                is CombatSystem.UnitRolls -> {
                    result += section(Res.string.rb_combat_unit_rolls, RuleArg.Values(rule.faces), part = system)
                    result += section(Res.string.rb_combat_unit_rolls_reach, part = system)
                    result += loser()
                }
            }
            result += combined()
            result +=
                when (val rule = config.mountain.defense) {
                    is MountainDefense.MultiplyFactor ->
                        section(
                            Res.string.rb_combat_mountain_multiply,
                            number(rule.factor),
                            part = { it.mountain.defense },
                        )
                    is MountainDefense.AddToRoll ->
                        section(Res.string.rb_combat_mountain_add, number(rule.bonus), part = { it.mountain.defense })
                }
            result +=
                if (combat.riverDefenseBonus > 0) {
                    section(
                        Res.string.rb_combat_river,
                        number(combat.riverDefenseBonus),
                        part = { it.combat.riverDefenseBonus },
                    )
                } else {
                    section(Res.string.rb_combat_river_none, part = { it.combat.riverDefenseBonus })
                }
            result +=
                when (combat.multipleZones) {
                    MultipleZonesRule.CHOOSE_ONE ->
                        section(
                            Res.string.rb_combat_zones_one,
                            part = { it.combat.multipleZones },
                        )
                    MultipleZonesRule.ALL_ENGAGED ->
                        section(
                            Res.string.rb_combat_zones_all,
                            part = { it.combat.multipleZones },
                        )
                }
            result += section(Res.string.rb_combat_war)
            return result
        }

        /** What happens to the losers after the casualty rolls; the scaled die eliminates them all anyway. */
        private fun loser(): List<RuleSection> =
            when (val rule = config.combat.loser) {
                LoserOutcome.Eliminated ->
                    listOf(
                        section(Res.string.rb_combat_loser_eliminated, part = { it.combat.loser }),
                    )
                is LoserOutcome.Retreat ->
                    listOfNotNull(
                        section(Res.string.rb_combat_loser_retreat, part = { it.combat.loser }),
                        section(Res.string.rb_combat_retreat_stand_check, part = { it.combat.loser })
                            .takeIf { rule.friendlyStandCheck },
                        section(Res.string.rb_combat_retreat_advance, part = { it.combat.loser })
                            .takeIf { rule.winnerMayAdvance },
                    )
            }

        private fun combined(): List<RuleSection> {
            val rule = config.combat.combinedAttack
            val part: (RulesConfig) -> Any = { it.combat.combinedAttack }
            return listOfNotNull(
                section(
                    Res.string.rb_combat_combined,
                    number(rule.attackerFactor),
                    number(rule.defenderFactor),
                    number(rule.navalDefenderFactor),
                    part = part,
                ),
                rule.bothAttackersLostFrom?.let {
                    section(
                        Res.string.rb_combat_combined_both_lost,
                        number(it),
                        part = part,
                    )
                },
                section(Res.string.rb_combat_combined_no_mountain, part = part).takeIf { !rule.allowedAgainstMountain },
            )
        }

        private fun transport(): List<RuleSection> {
            val transport = config.transport
            val embark =
                when (val cost = transport.embarkCost) {
                    is EmbarkCost.Points ->
                        section(
                            Res.string.rb_transport_embark_points,
                            number(cost.boarding),
                            number(cost.landing),
                            part = { it.transport.embarkCost },
                        )
                    EmbarkCost.WholeMovement ->
                        section(
                            Res.string.rb_transport_embark_whole,
                            part = { it.transport.embarkCost },
                        )
                }
            val bridge =
                transport.straitBridge?.let {
                    section(
                        Res.string.rb_transport_bridge,
                        number(it.countersPerTurn),
                        number(it.cost),
                        part = { config -> config.transport.straitBridge },
                    )
                } ?: section(Res.string.rb_transport_bridge_none, part = { it.transport.straitBridge })
            return listOf(
                section(
                    Res.string.rb_transport_capacity,
                    number(transport.navalCapacity),
                    number(transport.airCapacity),
                    part = { it.transport.navalCapacity to it.transport.airCapacity },
                ),
                embark,
                section(Res.string.rb_transport_where),
                section(Res.string.rb_transport_travel),
                bridge,
            )
        }

        private fun conquest(): List<RuleSection> =
            listOf(
                section(Res.string.rb_conquest_when),
                when (config.cityCapture) {
                    CityCaptureRule.OCCUPIED_OR_ENCIRCLED ->
                        section(
                            Res.string.rb_conquest_encircled,
                            part = { it.cityCapture },
                        )
                    CityCaptureRule.OCCUPIED_AT_END_OF_TURN ->
                        section(Res.string.rb_conquest_occupied_only, part = { it.cityCapture })
                },
                section(Res.string.rb_conquest_territory),
                section(Res.string.rb_conquest_surrender),
                section(Res.string.rb_conquest_nation),
            )

        private fun reinforcements(): List<RuleSection> {
            val specials =
                when (val selection = config.specials) {
                    SpecialSelection.None -> section(Res.string.rb_reinf_specials_none, part = { it.specials })
                    SpecialSelection.All ->
                        section(
                            Res.string.rb_reinf_specials_all,
                            number(source.setup.specials.size),
                            part = { it.specials },
                        )
                    is SpecialSelection.Only ->
                        section(
                            Res.string.rb_reinf_specials_some,
                            number(selection.activeSpecials(source.setup).size),
                            number(source.setup.specials.size),
                            part = { it.specials },
                        )
                }
            val entries =
                config.warEntry.delayed.map { entry ->
                    val name = RuleArg.Name(source.catalog.nation(entry.nation)?.name ?: entry.nation.value)
                    val part: (RulesConfig) -> Any? = { it.warEntry.entryOf(entry.nation) }
                    if (entry.unlessAttacked) {
                        section(Res.string.rb_war_delayed_attackable, name, number(entry.earliestTurn), part = part)
                    } else {
                        section(Res.string.rb_war_delayed_protected, name, number(entry.earliestTurn), part = part)
                    }
                }
            return listOf(
                section(Res.string.rb_reinf_place),
                section(Res.string.rb_reinf_invaded),
                section(Res.string.rb_reinf_lost),
                specials,
            ) + entries.ifEmpty { listOf(section(Res.string.rb_war_none_delayed, part = { it.warEntry })) }
        }

        private fun cityConditions(rules: RulesConfig): List<CityVictoryCondition> = source.setup.cityVictoryWith(rules)

        private fun victory(): List<RuleSection> {
            val cities =
                cityConditions(config).map { condition ->
                    val names = RuleArg.Names(condition.cities.map(source.map::cityName))
                    when (condition) {
                        is CityVictoryCondition.HoldAll ->
                            section(
                                Res.string.rb_victory_hold_all,
                                number(condition.cities.size),
                                names,
                                part = ::cityConditions,
                            )
                        is CityVictoryCondition.HoldAtLeastAtEnd -> {
                            val sides = condition.sides
                            if (sides == null) {
                                section(
                                    Res.string.rb_victory_hold_at_end,
                                    number(condition.minimum),
                                    number(condition.cities.size),
                                    names,
                                    part = ::cityConditions,
                                )
                            } else {
                                section(
                                    Res.string.rb_victory_hold_at_end_sides,
                                    RuleArg.Sides(sides.sortedBy { it.ordinal }),
                                    number(condition.minimum),
                                    number(condition.cities.size),
                                    names,
                                    part = ::cityConditions,
                                )
                            }
                        }
                    }
                }
            val afterLastTurn =
                when (config.victory.afterLastTurn) {
                    AfterLastTurn.DRAW -> section(Res.string.rb_victory_after_draw, part = { it.victory.afterLastTurn })
                    AfterLastTurn.KEEP_PLAYING ->
                        section(Res.string.rb_victory_after_keep_playing, part = { it.victory.afterLastTurn })
                }
            val surrenders =
                Victory.surrenderGoals(source.map, source.catalog, source.setup).map { goal ->
                    section(
                        Res.string.rb_victory_surrender,
                        RuleArg.OfSides(goal.coalition),
                        RuleArg.Names(goal.nations.map { source.catalog.nation(it)?.name ?: it.value }),
                    )
                }
            return listOf(section(Res.string.rb_victory_when)) + surrenders +
                listOf(
                    section(Res.string.rb_victory_annihilation),
                    section(
                        Res.string.rb_victory_ratio,
                        number(config.victory.forceRatio),
                        part = { it.victory.forceRatio },
                    ),
                ) + cities.ifEmpty { listOf(section(Res.string.rb_victory_cities_none, part = ::cityConditions)) } +
                listOf(section(Res.string.rb_victory_priority), afterLastTurn)
        }
    }
}

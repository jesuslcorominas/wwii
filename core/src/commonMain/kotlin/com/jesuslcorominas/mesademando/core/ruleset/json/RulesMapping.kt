package com.jesuslcorominas.mesademando.core.ruleset.json

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.CityCaptureRule
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryRules
import com.jesuslcorominas.mesademando.core.ruleset.CombatRules
import com.jesuslcorominas.mesademando.core.ruleset.CombatSystem
import com.jesuslcorominas.mesademando.core.ruleset.CombinedAttackRules
import com.jesuslcorominas.mesademando.core.ruleset.DelayedEntry
import com.jesuslcorominas.mesademando.core.ruleset.EmbarkCost
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeTieBreak
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import com.jesuslcorominas.mesademando.core.ruleset.MountainDefense
import com.jesuslcorominas.mesademando.core.ruleset.MountainMovement
import com.jesuslcorominas.mesademando.core.ruleset.MountainRules
import com.jesuslcorominas.mesademando.core.ruleset.MovementRules
import com.jesuslcorominas.mesademando.core.ruleset.MultipleZonesRule
import com.jesuslcorominas.mesademando.core.ruleset.PassOverRule
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.SpecialSelection
import com.jesuslcorominas.mesademando.core.ruleset.StraitBridge
import com.jesuslcorominas.mesademando.core.ruleset.TransportRules
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderSegment
import com.jesuslcorominas.mesademando.core.ruleset.VictoryRules
import com.jesuslcorominas.mesademando.core.ruleset.WarEntryRules
import com.jesuslcorominas.mesademando.core.setup.SpecialId

// Conversion between RulesConfig and its DTOs, shared by RulesJson and GameJson. Domain constructors
// validate the values, so an invalid config fails with IllegalArgumentException, which both report as a
// malformed document.

internal fun RulesConfig.toRulesDto() =
    RulesDto(
        movement = MovementDto(movement.factors.toDto(), movement.riverCrossingCost),
        combat =
            CombatDto(
                factors = combat.factors.toDto(),
                system =
                    when (val system = combat.system) {
                        is CombatSystem.ScaledDie -> ScaledDieDto(system.faces, system.maxCountersPerSide)
                        is CombatSystem.UnitRolls -> UnitRollsDto(system.faces)
                    },
                combinedAttack =
                    with(combat.combinedAttack) {
                        CombinedAttackDto(
                            attackerFactor,
                            defenderFactor,
                            navalDefenderFactor,
                            bothAttackersLostFrom,
                            allowedAgainstMountain,
                        )
                    },
                riverDefenseBonus = combat.riverDefenseBonus,
                multipleZones =
                    when (combat.multipleZones) {
                        MultipleZonesRule.CHOOSE_ONE -> MultipleZonesDto.CHOOSE_ONE
                        MultipleZonesRule.ALL_ENGAGED -> MultipleZonesDto.ALL_ENGAGED
                    },
                loser =
                    when (val loser = combat.loser) {
                        LoserOutcome.Eliminated -> LoserEliminatedDto
                        is LoserOutcome.Retreat -> LoserRetreatDto(loser.winnerMayAdvance, loser.friendlyStandCheck)
                    },
            ),
        mountain =
            MountainDto(
                movement =
                    when (val movement = mountain.movement) {
                        is MountainMovement.PenaltyWhenCrossed -> PenaltyWhenCrossedDto(movement.points)
                        is MountainMovement.CostPerHex -> CostPerHexDto(movement.cost)
                    },
                defense =
                    when (val defense = mountain.defense) {
                        is MountainDefense.MultiplyFactor -> MultiplyFactorDto(defense.factor)
                        is MountainDefense.AddToRoll -> AddToRollDto(defense.bonus)
                    },
            ),
        passOver =
            when (val rule = passOver) {
                PassOverRule.Never -> PassOverNeverDto
                is PassOverRule.OwnSurface -> PassOverOwnSurfaceDto(rule.extraCost)
            },
        transport =
            TransportDto(
                navalCapacity = transport.navalCapacity,
                airCapacity = transport.airCapacity,
                embarkCost =
                    when (val cost = transport.embarkCost) {
                        is EmbarkCost.Points -> EmbarkPointsDto(cost.boarding, cost.landing)
                        EmbarkCost.WholeMovement -> EmbarkWholeMovementDto
                    },
                straitBridge = transport.straitBridge?.let { StraitBridgeDto(it.countersPerTurn, it.cost) },
            ),
        turnOrder =
            turnOrder.segments.map { segment ->
                val sides = segment.rule.sides.map { it.toDto() }
                val rule =
                    when (val rule = segment.rule) {
                        is TurnOrderRule.Fixed -> FixedOrderDto(sides)
                        is TurnOrderRule.Initiative ->
                            InitiativeOrderDto(
                                sides,
                                when (rule.tieBreak) {
                                    InitiativeTieBreak.REVERSE_PREVIOUS_ORDER -> TieBreakDto.REVERSE_PREVIOUS_ORDER
                                },
                                rule.faces,
                            )
                    }
                TurnOrderSegmentDto(segment.fromTurn, rule)
            },
        cityCapture =
            when (cityCapture) {
                CityCaptureRule.OCCUPIED_OR_ENCIRCLED -> CityCaptureDto.OCCUPIED_OR_ENCIRCLED
                CityCaptureRule.OCCUPIED_AT_END_OF_TURN -> CityCaptureDto.OCCUPIED_AT_END_OF_TURN
            },
        cityVictory =
            cityVictory.conditions.map { it.toDto() },
        specials =
            when (val selection = specials) {
                SpecialSelection.None -> SpecialsNoneDto
                SpecialSelection.All -> SpecialsAllDto
                is SpecialSelection.Only -> SpecialsOnlyDto(selection.ids.map { it.value }.sorted())
            },
        warEntry = warEntry.delayed.map { DelayedEntryDto(it.nation.value, it.earliestTurn, it.unlessAttacked) },
        victory =
            VictoryDto(
                forceRatio = victory.forceRatio,
                afterLastTurn =
                    when (victory.afterLastTurn) {
                        AfterLastTurn.DRAW -> AfterLastTurnDto.DRAW
                        AfterLastTurn.KEEP_PLAYING -> AfterLastTurnDto.KEEP_PLAYING
                    },
            ),
    )

internal fun RulesDto.toRulesConfig(): RulesConfig {
    if (specials is SpecialsOnlyDto) {
        require(specials.ids.distinct().size == specials.ids.size) { "a special appears more than once" }
    }
    return RulesConfig(
        movement = MovementRules(movement.factors.toDomain(), movement.riverCrossingCost),
        combat =
            CombatRules(
                factors = combat.factors.toDomain(),
                system =
                    when (val system = combat.system) {
                        is ScaledDieDto -> CombatSystem.ScaledDie(system.faces, system.maxCountersPerSide)
                        is UnitRollsDto -> CombatSystem.UnitRolls(system.faces)
                    },
                combinedAttack =
                    with(combat.combinedAttack) {
                        CombinedAttackRules(
                            attackerFactor,
                            defenderFactor,
                            navalDefenderFactor,
                            bothAttackersLostFrom,
                            allowedAgainstMountain,
                        )
                    },
                riverDefenseBonus = combat.riverDefenseBonus,
                multipleZones =
                    when (combat.multipleZones) {
                        MultipleZonesDto.CHOOSE_ONE -> MultipleZonesRule.CHOOSE_ONE
                        MultipleZonesDto.ALL_ENGAGED -> MultipleZonesRule.ALL_ENGAGED
                    },
                loser =
                    when (val loser = combat.loser) {
                        LoserEliminatedDto -> LoserOutcome.Eliminated
                        is LoserRetreatDto -> LoserOutcome.Retreat(loser.winnerMayAdvance, loser.friendlyStandCheck)
                    },
            ),
        mountain =
            MountainRules(
                movement =
                    when (val movement = mountain.movement) {
                        is PenaltyWhenCrossedDto -> MountainMovement.PenaltyWhenCrossed(movement.points)
                        is CostPerHexDto -> MountainMovement.CostPerHex(movement.cost)
                    },
                defense =
                    when (val defense = mountain.defense) {
                        is MultiplyFactorDto -> MountainDefense.MultiplyFactor(defense.factor)
                        is AddToRollDto -> MountainDefense.AddToRoll(defense.bonus)
                    },
            ),
        passOver =
            when (val rule = passOver) {
                PassOverNeverDto -> PassOverRule.Never
                is PassOverOwnSurfaceDto -> PassOverRule.OwnSurface(rule.extraCost)
            },
        transport =
            TransportRules(
                navalCapacity = transport.navalCapacity,
                airCapacity = transport.airCapacity,
                embarkCost =
                    when (val cost = transport.embarkCost) {
                        is EmbarkPointsDto -> EmbarkCost.Points(cost.boarding, cost.landing)
                        EmbarkWholeMovementDto -> EmbarkCost.WholeMovement
                    },
                straitBridge = transport.straitBridge?.let { StraitBridge(it.countersPerTurn, it.cost) },
            ),
        turnOrder =
            TurnOrder(
                turnOrder.map { segment ->
                    val sides = segment.rule.sides.map { it.toDomain() }
                    val rule =
                        when (val rule = segment.rule) {
                            is FixedOrderDto -> TurnOrderRule.Fixed(sides)
                            is InitiativeOrderDto ->
                                TurnOrderRule.Initiative(
                                    sides,
                                    when (rule.tieBreak) {
                                        TieBreakDto.REVERSE_PREVIOUS_ORDER -> InitiativeTieBreak.REVERSE_PREVIOUS_ORDER
                                    },
                                    rule.faces,
                                )
                        }
                    TurnOrderSegment(segment.fromTurn, rule)
                },
            ),
        cityCapture =
            when (cityCapture) {
                CityCaptureDto.OCCUPIED_OR_ENCIRCLED -> CityCaptureRule.OCCUPIED_OR_ENCIRCLED
                CityCaptureDto.OCCUPIED_AT_END_OF_TURN -> CityCaptureRule.OCCUPIED_AT_END_OF_TURN
            },
        cityVictory =
            CityVictoryRules(
                cityVictory.map { it.toDomain() },
            ),
        specials =
            when (specials) {
                SpecialsNoneDto -> SpecialSelection.None
                SpecialsAllDto -> SpecialSelection.All
                is SpecialsOnlyDto -> SpecialSelection.Only(specials.ids.map(::SpecialId).toSet())
            },
        warEntry =
            WarEntryRules(
                warEntry.map { DelayedEntry(NationId(it.nation), it.earliestTurn, it.unlessAttacked) },
            ),
        victory =
            VictoryRules(
                forceRatio = victory.forceRatio,
                afterLastTurn =
                    when (victory.afterLastTurn) {
                        AfterLastTurnDto.DRAW -> AfterLastTurn.DRAW
                        AfterLastTurnDto.KEEP_PLAYING -> AfterLastTurn.KEEP_PLAYING
                    },
            ),
    )
}

private fun Map<CounterType, Int>.toDto() =
    FactorsDto(getValue(CounterType.LAND), getValue(CounterType.NAVAL), getValue(CounterType.AIR))

private fun FactorsDto.toDomain() = mapOf(CounterType.LAND to land, CounterType.NAVAL to naval, CounterType.AIR to air)

private fun Side.toDto() =
    when (this) {
        Side.AXIS -> RulesSideDto.AXIS
        Side.WESTERN_ALLIES -> RulesSideDto.WESTERN_ALLIES
        Side.USSR -> RulesSideDto.USSR
        Side.NEUTRAL -> RulesSideDto.NEUTRAL
    }

private fun RulesSideDto.toDomain() =
    when (this) {
        RulesSideDto.AXIS -> Side.AXIS
        RulesSideDto.WESTERN_ALLIES -> Side.WESTERN_ALLIES
        RulesSideDto.USSR -> Side.USSR
        RulesSideDto.NEUTRAL -> Side.NEUTRAL
    }

/** A city condition in the JSON form shared by the rules and the scenarios of the setup. */
internal fun CityVictoryCondition.toDto(): CityVictoryDto {
    val cities = cities.map { it.value }
    return when (this) {
        is CityVictoryCondition.HoldAll -> HoldAllDto(cities)
        is CityVictoryCondition.HoldAtLeastAtEnd ->
            HoldAtLeastAtEndDto(cities, minimum, sides?.sortedBy { it.ordinal }?.map { it.toDto() })
    }
}

/** The city condition of [CityVictoryDto]. Throws [IllegalArgumentException] if it is not a valid one. */
internal fun CityVictoryDto.toDomain(): CityVictoryCondition {
    val cities = cities.map(::CityId)
    return when (this) {
        is HoldAllDto -> CityVictoryCondition.HoldAll(cities)
        is HoldAtLeastAtEndDto -> {
            val sides = sides?.map { it.toDomain() }
            require(sides == null || sides.distinct().size == sides.size) {
                "Sides must not repeat in a city condition"
            }
            CityVictoryCondition.HoldAtLeastAtEnd(cities, minimum, sides?.toSet())
        }
    }
}

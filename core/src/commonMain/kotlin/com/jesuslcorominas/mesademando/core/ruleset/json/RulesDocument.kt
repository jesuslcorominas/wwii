package com.jesuslcorominas.mesademando.core.ruleset.json

import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Serialized form of a rules config (see docs/reglamento.md): the body of a ruleset file in
// data/rulesets/ and the "rules" of a saved game. Every value is written, never a preset id, so a saved
// game keeps the rules it was played with even if a preset changes.

@Serializable
internal data class RulesetDocument(
    val formatVersion: Int,
    val id: String,
    val name: String,
    val rules: RulesDto,
    val order: Int = RulesPreset.LAST,
)

@Serializable
internal data class RulesDto(
    val movement: MovementDto,
    val combat: CombatDto,
    val mountain: MountainDto,
    val passOver: PassOverDto,
    val transport: TransportDto,
    val turnOrder: List<TurnOrderSegmentDto>,
    val cityCapture: CityCaptureDto,
    val cityVictory: List<CityVictoryDto>,
    val specials: SpecialsDto,
    val warEntry: List<DelayedEntryDto>,
    val victory: VictoryDto,
)

@Serializable
internal data class FactorsDto(
    val land: Int,
    val naval: Int,
    val air: Int,
)

@Serializable
internal data class MovementDto(
    val factors: FactorsDto,
    val riverCrossingCost: Int,
)

@Serializable
internal data class CombatDto(
    val factors: FactorsDto,
    val system: CombatSystemDto,
    val combinedAttack: CombinedAttackDto,
    val riverDefenseBonus: Int,
    val multipleZones: MultipleZonesDto,
    val loser: LoserDto,
)

@Serializable
internal sealed class CombatSystemDto {
    abstract val faces: List<Int>
}

@Serializable
@SerialName("scaled_die")
internal data class ScaledDieDto(
    override val faces: List<Int>,
    val maxCountersPerSide: Int? = null,
) : CombatSystemDto()

@Serializable
@SerialName("unit_rolls")
internal data class UnitRollsDto(
    override val faces: List<Int>,
) : CombatSystemDto()

@Serializable
internal data class CombinedAttackDto(
    val attackerFactor: Int,
    val defenderFactor: Int,
    val navalDefenderFactor: Int,
    val bothAttackersLostFrom: Int? = null,
    val allowedAgainstMountain: Boolean,
)

@Serializable
internal enum class MultipleZonesDto {
    @SerialName("choose_one")
    CHOOSE_ONE,

    @SerialName("all_engaged")
    ALL_ENGAGED,
}

@Serializable
internal sealed class LoserDto

@Serializable
@SerialName("eliminated")
internal data object LoserEliminatedDto : LoserDto()

@Serializable
@SerialName("retreat")
internal data class LoserRetreatDto(
    val winnerMayAdvance: Boolean,
    val friendlyStandCheck: Boolean,
) : LoserDto()

@Serializable
internal data class MountainDto(
    val movement: MountainMovementDto,
    val defense: MountainDefenseDto,
)

@Serializable
internal sealed class MountainMovementDto

@Serializable
@SerialName("penalty_when_crossed")
internal data class PenaltyWhenCrossedDto(
    val points: Int,
) : MountainMovementDto()

@Serializable
@SerialName("cost_per_hex")
internal data class CostPerHexDto(
    val cost: Int,
) : MountainMovementDto()

@Serializable
internal sealed class MountainDefenseDto

@Serializable
@SerialName("multiply_factor")
internal data class MultiplyFactorDto(
    val factor: Int,
) : MountainDefenseDto()

@Serializable
@SerialName("add_to_roll")
internal data class AddToRollDto(
    val bonus: Int,
) : MountainDefenseDto()

@Serializable
internal sealed class PassOverDto

@Serializable
@SerialName("never")
internal data object PassOverNeverDto : PassOverDto()

@Serializable
@SerialName("own_surface")
internal data class PassOverOwnSurfaceDto(
    val extraCost: Int,
) : PassOverDto()

@Serializable
internal data class TransportDto(
    val navalCapacity: Int,
    val airCapacity: Int,
    val embarkCost: EmbarkCostDto,
    val straitBridge: StraitBridgeDto? = null,
)

@Serializable
internal sealed class EmbarkCostDto

@Serializable
@SerialName("points")
internal data class EmbarkPointsDto(
    val boarding: Int,
    val landing: Int,
) : EmbarkCostDto()

@Serializable
@SerialName("whole_movement")
internal data object EmbarkWholeMovementDto : EmbarkCostDto()

@Serializable
internal data class StraitBridgeDto(
    val countersPerTurn: Int,
    val cost: Int,
)

@Serializable
internal data class TurnOrderSegmentDto(
    val fromTurn: Int,
    val rule: TurnOrderRuleDto,
)

@Serializable
internal sealed class TurnOrderRuleDto {
    abstract val sides: List<RulesSideDto>
}

@Serializable
@SerialName("fixed")
internal data class FixedOrderDto(
    override val sides: List<RulesSideDto>,
) : TurnOrderRuleDto()

@Serializable
@SerialName("initiative")
internal data class InitiativeOrderDto(
    override val sides: List<RulesSideDto>,
    val tieBreak: TieBreakDto,
    val faces: List<Int>,
) : TurnOrderRuleDto()

@Serializable
internal enum class TieBreakDto {
    @SerialName("reverse_previous_order")
    REVERSE_PREVIOUS_ORDER,
}

@Serializable
internal enum class CityCaptureDto {
    @SerialName("occupied_or_encircled")
    OCCUPIED_OR_ENCIRCLED,

    @SerialName("occupied_at_end_of_turn")
    OCCUPIED_AT_END_OF_TURN,
}

@Serializable
internal sealed class CityVictoryDto {
    abstract val cities: List<String>
}

@Serializable
@SerialName("hold_all")
internal data class HoldAllDto(
    override val cities: List<String>,
) : CityVictoryDto()

@Serializable
@SerialName("hold_at_least_at_end")
internal data class HoldAtLeastAtEndDto(
    override val cities: List<String>,
    val minimum: Int,
    // Optional: only coalitions with one of these sides can meet it. Absent: any coalition.
    val sides: List<RulesSideDto>? = null,
) : CityVictoryDto()

@Serializable
internal sealed class SpecialsDto

@Serializable
@SerialName("none")
internal data object SpecialsNoneDto : SpecialsDto()

@Serializable
@SerialName("all")
internal data object SpecialsAllDto : SpecialsDto()

@Serializable
@SerialName("only")
internal data class SpecialsOnlyDto(
    val ids: List<String>,
) : SpecialsDto()

@Serializable
internal data class DelayedEntryDto(
    val nation: String,
    val earliestTurn: Int,
    val unlessAttacked: Boolean,
)

@Serializable
internal data class VictoryDto(
    val forceRatio: Int,
    val afterLastTurn: AfterLastTurnDto,
)

@Serializable
internal enum class AfterLastTurnDto {
    @SerialName("draw")
    DRAW,

    @SerialName("keep_playing")
    KEEP_PLAYING,
}

@Serializable
internal enum class RulesSideDto {
    @SerialName("axis")
    AXIS,

    @SerialName("western_allies")
    WESTERN_ALLIES,

    @SerialName("ussr")
    USSR,

    @SerialName("neutral")
    NEUTRAL,
}

package com.jesuslcorominas.mesademando.core.game.json

import com.jesuslcorominas.mesademando.core.ruleset.json.RulesDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Serialized form of game states and saved games (see docs/motor-estado.md). Kept apart from the domain
// model so the format can evolve on its own. Polymorphic entries use the "type" key. Seeds and generator
// states are 64-bit and travel as decimal text: JavaScript and Firestore numbers only keep 53 bits.

@Serializable
internal data class StateDocument(
    val formatVersion: Int,
    val state: StateDto,
)

@Serializable
internal data class SavedGameDocument(
    val formatVersion: Int,
    val initial: StateDto,
    val actions: List<ActionDto> = emptyList(),
    val seats: List<SeatDto>? = null,
    val aiProfile: String? = null,
)

@Serializable
internal data class SeatDto(
    val player: String,
    val sides: List<GameSideDto>,
)

@Serializable
internal data class StateDto(
    val map: String,
    val catalog: String,
    val setup: String,
    val ruleset: String,
    val rules: RulesDto,
    val seed: String,
    val rng: String,
    val turn: Int,
    val side: GameSideDto,
    val phase: String,
    val turnOrder: List<GameSideDto>,
    val counters: List<CounterStateDto> = emptyList(),
    val cities: List<CityOwnerDto> = emptyList(),
    val nations: List<NationStatusDto> = emptyList(),
    val moved: List<String> = emptyList(),
    val mustAttack: List<MustAttackDto> = emptyList(),
    val fought: List<String> = emptyList(),
    val pendingAdvance: PendingAdvanceDto? = null,
    val transportSpent: List<CounterAmountDto> = emptyList(),
    val bridgeCrossings: List<CounterAmountDto> = emptyList(),
    val result: ResultDto? = null,
)

@Serializable
internal sealed class ResultDto {
    abstract val turn: Int
}

@Serializable
@SerialName("won")
internal data class WonDto(
    val sides: List<GameSideDto>,
    val reason: VictoryReasonDto,
    override val turn: Int,
) : ResultDto()

@Serializable
@SerialName("drawn")
internal data class DrawnDto(
    val reason: DrawReasonDto,
    override val turn: Int,
) : ResultDto()

@Serializable
internal enum class VictoryReasonDto {
    @SerialName("surrender")
    SURRENDER,

    @SerialName("annihilation")
    ANNIHILATION,

    @SerialName("force_ratio")
    FORCE_RATIO,

    @SerialName("hold_all_cities")
    HOLD_ALL_CITIES,

    @SerialName("hold_cities_at_end")
    HOLD_CITIES_AT_END,
}

@Serializable
internal enum class DrawReasonDto {
    @SerialName("campaign_over")
    CAMPAIGN_OVER,

    @SerialName("simultaneous_victory")
    SIMULTANEOUS_VICTORY,
}

@Serializable
internal data class PendingAdvanceDto(
    val hexes: List<HexDto>,
    val counters: List<String>,
)

@Serializable
internal data class CounterAmountDto(
    val counter: String,
    val amount: Int,
)

@Serializable
internal data class MustAttackDto(
    val counter: String,
    val targets: List<HexDto>,
)

@Serializable
internal data class HexDto(
    val q: Int,
    val r: Int,
)

@Serializable
internal data class CounterStateDto(
    val id: String,
    val location: LocationDto,
)

@Serializable
internal sealed class LocationDto

@Serializable
@SerialName("on_map")
internal data class OnMapDto(
    val hex: HexDto,
) : LocationDto()

@Serializable
@SerialName("pending_deployment")
internal data class PendingDeploymentDto(
    val territory: String,
) : LocationDto()

@Serializable
@SerialName("reserve")
internal data object ReserveDto : LocationDto()

@Serializable
@SerialName("aboard")
internal data class AboardDto(
    val carrier: String,
) : LocationDto()

@Serializable
@SerialName("eliminated")
internal data object EliminatedDto : LocationDto()

@Serializable
internal data class CityOwnerDto(
    val city: String,
    val nation: String,
)

@Serializable
internal data class NationStatusDto(
    val nation: String,
    val side: GameSideDto,
    val atWar: Boolean,
)

@Serializable
internal sealed class ActionDto {
    abstract val side: GameSideDto
}

@Serializable
@SerialName("end_phase")
internal data class EndPhaseDto(
    override val side: GameSideDto,
) : ActionDto()

@Serializable
@SerialName("lose_turn")
internal data class LoseTurnDto(
    override val side: GameSideDto,
) : ActionDto()

@Serializable
@SerialName("place_counter")
internal data class PlaceCounterDto(
    override val side: GameSideDto,
    val counter: String,
    val hex: HexDto,
) : ActionDto()

@Serializable
@SerialName("move_counter")
internal data class MoveCounterDto(
    override val side: GameSideDto,
    val counter: String,
    val path: List<HexDto>,
) : ActionDto()

@Serializable
@SerialName("declare_combat")
internal data class DeclareCombatDto(
    override val side: GameSideDto,
    val targets: List<HexDto>,
    val attackers: List<String>,
) : ActionDto()

@Serializable
@SerialName("embark")
internal data class EmbarkDto(
    override val side: GameSideDto,
    val counter: String,
    val carrier: String,
    val path: List<HexDto> = emptyList(),
) : ActionDto()

@Serializable
@SerialName("advance_after_combat")
internal data class AdvanceAfterCombatDto(
    override val side: GameSideDto,
    val counter: String,
    val hex: HexDto,
) : ActionDto()

@Serializable
@SerialName("disembark")
internal data class DisembarkDto(
    override val side: GameSideDto,
    val counter: String,
    val hex: HexDto,
) : ActionDto()

@Serializable
internal enum class GameSideDto {
    @SerialName("axis")
    AXIS,

    @SerialName("western_allies")
    WESTERN_ALLIES,

    @SerialName("ussr")
    USSR,

    @SerialName("neutral")
    NEUTRAL,
}

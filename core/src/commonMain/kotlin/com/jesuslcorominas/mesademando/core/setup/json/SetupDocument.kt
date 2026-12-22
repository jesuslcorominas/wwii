package com.jesuslcorominas.mesademando.core.setup.json

import com.jesuslcorominas.mesademando.core.ruleset.json.CityVictoryDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Serialized form of a game setup (see docs/formato-despliegue.md). Kept apart from the domain model so
// the file format can evolve on its own. Polymorphic entries use the "type" key. Version 1 documents are
// read by renaming `turns` to `lastTurn` (see SetupJson); the scenario keys only exist in version 2.

@Serializable
internal data class SetupDocument(
    val formatVersion: Int,
    val id: String,
    val name: String,
    val description: String? = null,
    val catalog: String,
    val firstTurn: Int = 1,
    val lastTurn: Int,
    val region: List<String>? = null,
    val nations: List<String>? = null,
    val cityOwners: Map<String, String> = emptyMap(),
    val nationStatus: List<NationStatusDto> = emptyList(),
    // Same form as the city conditions of the rules (hold_all, hold_at_least_at_end).
    val victory: List<CityVictoryDto>? = null,
    val deployment: List<DeploymentDto> = emptyList(),
    val reinforcements: List<ReinforcementDto> = emptyList(),
    val specials: List<SpecialDto> = emptyList(),
    val calendar: CalendarDto? = null,
)

@Serializable
internal data class NationStatusDto(
    val nation: String,
    val side: SetupSideDto,
    val atWar: Boolean,
)

@Serializable
internal data class CalendarDto(
    val startYear: Int,
    val startMonth: Int,
    val monthsPerTurn: Int,
)

@Serializable
internal data class DeploymentDto(
    val nation: String,
    val territory: String,
    val land: Int = 0,
    val naval: Int = 0,
    val air: Int = 0,
)

@Serializable
internal data class ReinforcementDto(
    val turn: Int,
    val nation: String,
    val land: Int = 0,
    val naval: Int = 0,
    val air: Int = 0,
)

@Serializable
internal sealed class SpecialDto {
    abstract val id: String
    abstract val name: String
}

@Serializable
@SerialName("deferred_entry")
internal data class DeferredEntryDto(
    override val id: String,
    override val name: String,
    val nations: List<DeferredNationDto>,
) : SpecialDto()

@Serializable
internal data class DeferredNationDto(
    val nation: String,
    val turn: Int,
)

@Serializable
@SerialName("volunteers")
internal data class VolunteersDto(
    override val id: String,
    override val name: String,
    val nation: String,
    val side: SetupSideDto,
    val turn: Int,
    val land: Int = 0,
    val naval: Int = 0,
    val air: Int = 0,
) : SpecialDto()

@Serializable
@SerialName("key_city_bonus")
internal data class KeyCityBonusDto(
    override val id: String,
    override val name: String,
    val bonuses: List<CityBonusDto>,
) : SpecialDto()

@Serializable
internal data class CityBonusDto(
    val cityId: String,
    val side: SetupSideDto,
    val nation: String,
    val land: Int = 0,
    val naval: Int = 0,
    val air: Int = 0,
)

@Serializable
@SerialName("join_side")
internal data class JoinSideDto(
    override val id: String,
    override val name: String,
    val nation: String,
    val side: SetupSideDto,
    val condition: ConditionDto,
) : SpecialDto()

@Serializable
internal sealed class ConditionDto

@Serializable
@SerialName("controls_city")
internal data class ControlsCityDto(
    val side: SetupSideDto,
    val cityId: String,
) : ConditionDto()

@Serializable
internal enum class SetupSideDto {
    @SerialName("axis")
    AXIS,

    @SerialName("western_allies")
    WESTERN_ALLIES,

    @SerialName("ussr")
    USSR,

    @SerialName("neutral")
    NEUTRAL,
}

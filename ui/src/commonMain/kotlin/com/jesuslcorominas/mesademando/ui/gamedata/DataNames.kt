package com.jesuslcorominas.mesademando.ui.gamedata

import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.MapDraft
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The names of the game data in one language, as `data/names/<language>.json` writes them: by the id of each
 * document and, inside it, by the ids of what it names. What is not here keeps the name the data give it.
 * See `docs/formato-nombres.md`.
 */
@Serializable
data class DataNames(
    val formatVersion: Int,
    val catalogs: Map<String, CatalogNames> = emptyMap(),
    val maps: Map<String, MapNames> = emptyMap(),
    val setups: Map<String, SetupNames> = emptyMap(),
    /** Name of each rule preset. */
    val rulesets: Map<String, String> = emptyMap(),
) {
    @Serializable
    data class CatalogNames(
        val name: String? = null,
        val nations: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class MapNames(
        val name: String? = null,
        val territories: Map<String, String> = emptyMap(),
        val cities: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class SetupNames(
        val name: String? = null,
        val description: String? = null,
        val specials: Map<String, String> = emptyMap(),
    )

    /** Every text of the file. */
    private val texts: List<String>
        get() =
            catalogs.values.flatMap { listOfNotNull(it.name) + it.nations.values } +
                maps.values.flatMap { listOfNotNull(it.name) + it.territories.values + it.cities.values } +
                setups.values.flatMap { listOfNotNull(it.name, it.description) + it.specials.values } +
                rulesets.values

    /** [catalog] with these names; everything else, as it was. */
    fun applyTo(catalog: NationCatalog): NationCatalog {
        val names = catalogs[catalog.id] ?: return catalog
        return NationCatalog.build(
            id = catalog.id,
            name = names.name ?: catalog.name,
            nations = catalog.nations.map { it.copy(name = names.nations[it.id.value] ?: it.name) },
            counters = catalog.entries,
        )
    }

    /** [map] with these names; everything else, as it was. */
    fun applyTo(map: HexMap): HexMap {
        val names = maps[map.id] ?: return map
        val draft = MapDraft.of(map)
        return draft
            .copy(
                name = names.name ?: map.name,
                territories = draft.territories.map { it.copy(name = names.territories[it.id.value] ?: it.name) },
                hexes =
                    draft.hexes.map { hex ->
                        val city = hex.city
                        val name = city?.let { names.cities[it.id.value] }
                        if (city == null || name == null) hex else hex.copy(city = city.copy(name = name))
                    },
            ).toMap()
    }

    /** [setup], written for [catalog], with these names; everything else, as it was. */
    fun applyTo(
        setup: GameSetup,
        catalog: NationCatalog,
    ): GameSetup {
        val names = setups[setup.id] ?: return setup
        return GameSetup.build(
            id = setup.id,
            name = names.name ?: setup.name,
            catalogId = setup.catalogId,
            lastTurn = setup.lastTurn,
            deployment = setup.deployment,
            reinforcements = setup.reinforcements,
            specials = setup.specials.map { it.copy(name = names.specials[it.id.value] ?: it.name) },
            catalog = catalog,
            calendar = setup.calendar,
            firstTurn = setup.firstTurn,
            region = setup.region,
            activeNations = setup.activeNations,
            initialCityOwners = setup.initialCityOwners,
            initialStatus = setup.initialStatus,
            victory = setup.victory,
            description = names.description ?: setup.description,
        )
    }

    /** [preset] with its name here; everything else, as it was. */
    fun applyTo(preset: RulesPreset): RulesPreset = preset.copy(name = rulesets[preset.id] ?: preset.name)

    companion object {
        private const val FORMAT_VERSION = 1

        /** Strict: a mistyped key would leave its names in the language of the data without a word. */
        private val json = Json

        /** Throws [IllegalArgumentException] if [text] is not a file of names or one of them is blank. */
        fun decode(text: String): DataNames {
            val names = json.decodeFromString(serializer(), text)
            require(names.formatVersion == FORMAT_VERSION) { "Unknown names format version ${names.formatVersion}" }
            require(names.texts.none { it.isBlank() }) { "A name is blank" }
            return names
        }
    }
}

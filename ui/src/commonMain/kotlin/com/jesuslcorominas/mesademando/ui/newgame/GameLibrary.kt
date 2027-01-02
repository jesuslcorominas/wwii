package com.jesuslcorominas.mesademando.ui.newgame

import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.ruleset.json.RulesJson
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.InvalidSetupException
import com.jesuslcorominas.mesademando.core.setup.SetupIssue
import com.jesuslcorominas.mesademando.core.setup.SetupMapValidator
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import com.jesuslcorominas.mesademando.ui.gamedata.DataNames

/**
 * A campaign or scenario that can be played: its setup with the catalog and map it fits and the rule
 * presets that fit all three. Everything comes from the data; the interface lists what is here.
 */
class PlayableSetup(
    val setup: GameSetup,
    val catalog: NationCatalog,
    val map: HexMap,
    /** Presets that fit these data, by [RulesPreset.order] and then in the order of the data; never empty. */
    val presets: List<RulesPreset>,
) {
    init {
        require(presets.isNotEmpty()) { "Setup ${setup.id} has no preset that fits it" }
    }

    /**
     * Sides that play: those of the catalog ([NationCatalog.playingSides]) or, when the setup lists its nations,
     * only those with an active nation on their starting side ([GameSetup.playingSides]).
     */
    val sides: List<Side>
        get() =
            setup.playingSides(catalog)?.let { s -> catalog.playingSides.filter { it in s } }
                ?: catalog.playingSides

    fun preset(id: String): RulesPreset = presets.first { it.id == id }
}

/**
 * Every [PlayableSetup] of the game data: the campaigns (setups without a region) first, then the scenarios by their
 * first turn, and in the order of the setup files when that ties.
 */
class GameLibrary(
    val setups: List<PlayableSetup>,
    /** The names of the data by language code; a language that is not here has the names of the data. */
    private val names: Map<String, DataNames> = emptyMap(),
) {
    /** The same data, which can also be named in the languages of [names]. */
    fun withNames(names: Map<String, DataNames>): GameLibrary = GameLibrary(setups, names)

    /**
     * The same data with their names in [language]: every screen reads the names from the library it is given.
     * Only names and descriptions change, so a game goes on with the data in any language. This same library when
     * there are no names in [language].
     *
     * Always called on the library as it was loaded: the one it gives does not carry the other languages, as naming
     * it again would leave the names of the language before wherever the next one lacks some.
     */
    fun inLanguage(language: String): GameLibrary {
        val names = names[language] ?: return this
        // Setups share their catalog, map and presets: each one is named once and is still shared.
        val catalogs = Renamed<NationCatalog>(names::applyTo)
        val maps = Renamed<HexMap>(names::applyTo)
        val presets = Renamed<RulesPreset>(names::applyTo)
        return GameLibrary(
            setups.map { playable ->
                val catalog = catalogs[playable.catalog]
                PlayableSetup(
                    setup = names.applyTo(playable.setup, catalog),
                    catalog = catalog,
                    map = maps[playable.map],
                    presets = playable.presets.map { presets[it] },
                )
            },
        )
    }

    /** What [rename] gives for each instance, worked out once. */
    private class Renamed<T : Any>(
        private val rename: (T) -> T,
    ) {
        private val done = ArrayList<Pair<T, T>>()

        operator fun get(original: T): T =
            done.firstOrNull { it.first === original }?.second
                ?: rename(original).also { done += original to it }
    }

    companion object {
        /**
         * Pairs the documents of the data: each setup with the catalog it names, the first map it fits and the
         * presets that build a valid [GameContext] with them. A setup with no catalog, map or preset is left out.
         * Throws if a document is malformed: the data ship with the app, so that is a build error.
         */
        fun of(documents: GameDocuments): GameLibrary {
            val catalogs = documents.catalogs.map(CatalogJson::decode)
            val maps = documents.maps.map(MapJson::decode)
            // Stable sort: presets of the same order keep the order of the data.
            val presets = documents.rulesets.map(RulesJson::decode).sortedBy { it.order }
            val setups =
                documents.setups.mapNotNull { text ->
                    // A setup only decodes against the catalog it was written for.
                    val (catalog, setup) =
                        catalogs.firstNotNullOfOrNull { catalog ->
                            decodeOrNull(text, catalog)?.let { catalog to it }
                        } ?: return@mapNotNull null
                    val map =
                        maps.firstOrNull { SetupMapValidator.validate(setup, catalog, it).isEmpty() }
                            ?: return@mapNotNull null
                    val fitting = presets.filter { fits(map, catalog, setup, it) }
                    if (fitting.isEmpty()) null else PlayableSetup(setup, catalog, map, fitting)
                }
            // Stable sort: the order of the files breaks the ties.
            return GameLibrary(setups.sortedWith(compareBy({ it.setup.region != null }, { it.setup.firstTurn })))
        }

        private fun decodeOrNull(
            text: String,
            catalog: NationCatalog,
        ): GameSetup? =
            try {
                SetupJson.decode(text, catalog)
            } catch (e: InvalidSetupException) {
                if (e.issues.any { it is SetupIssue.CatalogMismatch }) null else throw e
            }

        private fun fits(
            map: HexMap,
            catalog: NationCatalog,
            setup: GameSetup,
            preset: RulesPreset,
        ): Boolean =
            try {
                GameContext(map, catalog, setup, StandardRuleset(preset.config))
                true
            } catch (_: IllegalArgumentException) {
                false
            }
    }
}

/** Texts of the data files, by kind, in the order of the data index. */
data class GameDocuments(
    val maps: List<String>,
    val catalogs: List<String>,
    val setups: List<String>,
    val rulesets: List<String>,
)

package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.ScenarioMap
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The news of the end of a game: a short [headline] without a full stop and one sentence of [body]. */
@Serializable
data class EndingStory(
    val headline: String,
    val body: String,
)

/** An [EndingStory] by language code. */
typealias EndingTexts = Map<String, EndingStory>

/**
 * The story in [language]. On the web the resources arrive after the first composition, and until then every text is
 * empty, the code of the language too: the story is empty as well, and it is composed again once they are there.
 */
internal fun EndingTexts.inLanguage(language: String): EndingStory =
    if (language.isEmpty()) EndingStory("", "") else getValue(language)

/**
 * The news of a setup as `data/endings/` writes them: ids of the data, not checked against them until [resolve].
 * See `docs/formato-finales.md`.
 */
@Serializable
data class EndingsDefinition(
    val formatVersion: Int,
    val setup: String,
    val endings: List<Ending>,
    /** For a game nobody won; without it, the general news. */
    val draw: EndingTexts? = null,
) {
    /** The news when the coalition of [winner] wins [holds]ing those cities and [lacks]ing the others. */
    @Serializable
    data class Ending(
        /** A side of the winning coalition, by its name in the data (the lower case name of a [Side]). */
        val winner: String,
        val holds: List<String> = emptyList(),
        val lacks: List<String> = emptyList(),
        /** For who won, and for everybody when several people play at the device: in the third person. */
        val won: EndingTexts,
        val lost: EndingTexts,
        /** The drawing of the front page: the lower case name of a [Picture]. */
        val picture: String? = null,
    )

    /** These news matched with [library]; throws [IllegalArgumentException] with the reason if they do not fit. */
    fun resolve(library: GameLibrary): Endings {
        require(formatVersion == FORMAT_VERSION) { "Unknown endings format version $formatVersion" }
        val playable = requireNotNull(library.setups.firstOrNull { it.setup.id == setup }) { "Unknown setup $setup" }
        val map = ScenarioMap.crop(playable.map, playable.setup.region)

        fun cities(ids: List<String>) =
            ids.map { id ->
                CityId(id).also { requireNotNull(map.cityHex(it)) { "City $id is not on the map of $setup" } }
            }

        fun checked(texts: EndingTexts): EndingTexts {
            for (language in LANGUAGES) {
                val story = requireNotNull(texts[language]) { "An ending of $setup has no text in $language" }
                require(story.headline.isNotBlank() && story.body.isNotBlank()) { "An ending of $setup is blank" }
            }
            return texts
        }

        fun picture(name: String) =
            requireNotNull(Picture.entries.firstOrNull { it.name.lowercase() == name }) { "Unknown picture $name" }
        return Endings(
            setup = setup,
            cases =
                endings.map { ending ->
                    val side =
                        requireNotNull(Side.entries.firstOrNull { it.name.lowercase() == ending.winner }) {
                            "Unknown side ${ending.winner}"
                        }
                    require(side in playable.sides) { "Side ${ending.winner} does not play in $setup" }
                    Endings.Case(
                        winner = side,
                        holds = cities(ending.holds),
                        lacks = cities(ending.lacks),
                        won = checked(ending.won),
                        lost = checked(ending.lost),
                        picture = ending.picture?.let(::picture),
                    )
                },
            draw = draw?.let(::checked),
        )
    }

    companion object {
        private const val FORMAT_VERSION = 1

        /** The languages every text needs. */
        val LANGUAGES: Set<String> = setOf("es", "en")

        private val json = Json { ignoreUnknownKeys = true }

        /** Throws [IllegalArgumentException] if [text] is not a definition. */
        fun decode(text: String): EndingsDefinition = json.decodeFromString(serializer(), text)
    }
}

/** The news of the ends of the games of [setup], in the order they are tried. */
class Endings(
    val setup: String,
    val cases: List<Case>,
    val draw: EndingTexts?,
) {
    class Case(
        val winner: Side,
        val holds: List<CityId>,
        val lacks: List<CityId>,
        val won: EndingTexts,
        val lost: EndingTexts,
        val picture: Picture? = null,
    ) {
        /** The cities the texts speak of. */
        val cities: Set<CityId> get() = (holds + lacks).toSet()
    }

    /**
     * The first case true of [state], won by [winners], or null when there is none: what a text says of a city is
     * always what the board shows.
     */
    fun caseOf(
        state: GameState,
        winners: List<Side>,
    ): Case? =
        cases.firstOrNull { case ->
            case.winner in winners &&
                case.holds.all { state.controllerOf(it) in winners } &&
                case.lacks.none { state.controllerOf(it) in winners }
        }
}

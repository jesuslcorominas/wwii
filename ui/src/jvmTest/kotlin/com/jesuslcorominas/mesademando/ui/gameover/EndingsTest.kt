package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.ScenarioMap
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The news of `data/endings/`: that they fit the data, and that what they say is always true on the board. */
class EndingsTest {
    private val library = GameLibrary.of(TestData.documents())
    private val files: List<File> =
        File(System.getProperty("wwii.dataDir"), "endings").listFiles().orEmpty().sortedBy { it.name }
    private val real: List<Endings> = files.map { EndingsDefinition.decode(it.readText()).resolve(library) }

    private fun texts(endings: Endings): List<EndingTexts> =
        endings.cases.flatMap { listOf(it.won, it.lost) } + listOfNotNull(endings.draw)

    @Test
    fun everySetupOfTheAppHasItsFile() {
        assertEquals(library.setups.map { it.setup.id }.toSet(), real.map { it.setup }.toSet())
        assertEquals(real.map { "${it.setup}.json" }, files.map { it.name })
    }

    @Test
    fun theNewsAreEmptyUntilTheLanguageArrives() {
        for (texts in real.flatMap(::texts)) {
            assertEquals(EndingStory("", ""), texts.inLanguage(""))
            assertEquals(texts["en"], texts.inLanguage("en"))
            assertFailsWith<NoSuchElementException> { texts.inLanguage("xx") }
        }
    }

    @Test
    fun theNewsReadAsNewsAndNotAsRules() {
        val technical =
            Regex(
                "\\d|turno|ficha|\\bmeta\\b|condici|coalici|\\bturn\\b|counter|\\bgoal\\b|condition|coalition",
                RegexOption.IGNORE_CASE,
            )
        for (story in real.flatMap(::texts).flatMap { it.values }) {
            assertTrue(!technical.containsMatchIn(story.headline + story.body), "$story")
            assertTrue(!story.headline.endsWith('.') && story.body.endsWith('.'), "$story")
        }
    }

    /** The attack goes the way it went in history, with the west on the left. Endings are told by their headline. */
    @Test
    fun everyEndingHasTheDrawingOfItsHistory() {
        val expected =
            mapOf(
                "barbarroja-1941" to
                    listOf(
                        "Moscú ha caído" to "advance_east",
                        "El frente del Este ha cedido" to "advance_east",
                        "Moscú resiste" to "defence_from_west",
                    ),
                "europe-1939" to
                    listOf(
                        "Europa Occidental ha caído" to "advance_west",
                        "París ha caído" to "advance_west",
                        "Los Aliados piden el armisticio" to "armistice",
                        "Berlín ha capitulado" to "two_fronts",
                        "Europa ha resistido" to "defence_from_east",
                    ),
                "francia-1940" to
                    listOf(
                        "París ha caído" to "advance_west",
                        "El frente occidental ha cedido" to "advance_west",
                        "París resiste" to "defence_from_east",
                    ),
                "norte-africa-1941" to
                    listOf(
                        "Suez ha caído" to "advance_east",
                        "El desierto es del Eje" to "advance_east",
                        "El canal está a salvo" to "defence_from_west",
                    ),
            )

        val drawn =
            real.associate { endings ->
                endings.setup to
                    endings.cases.map { it.won.getValue("es").headline to it.picture?.name?.lowercase() }
            }

        assertEquals<Map<String, List<Pair<String, String?>>>>(expected, drawn)
    }

    /**
     * The cities of [map] that [story] names: in Spanish as the map writes them and in English by their ids, which
     * are their English names. The canal is that of Suez.
     */
    private fun citiesNamed(
        story: EndingStory,
        language: String,
        map: HexMap,
    ): Set<CityId> {
        val text = "${story.headline}. ${story.body}"

        fun says(name: String) = Regex("(?<!\\p{L})${Regex.escape(name)}(?!\\p{L})").containsMatchIn(text)
        val named =
            map.hexes.mapNotNull { it.city }.filter { city ->
                val english =
                    city.id.value
                        .split('-')
                        .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
                says(if (language == "es") city.name else english)
            }
        return named.map { it.id }.toSet() + if (says("canal")) setOf(CityId("suez")) else emptySet()
    }

    /** A text that says how a city ended is only true if its case asks for it. */
    @Test
    fun everyCityATextNamesIsDeclaredByItsCase() {
        for (endings in real) {
            val map = library.setups.first { it.setup.id == endings.setup }.map
            for (case in endings.cases) {
                for (texts in listOf(case.won, case.lost)) {
                    for ((language, story) in texts) {
                        val undeclared = citiesNamed(story, language, map) - (case.holds + case.lacks).toSet()
                        assertEquals(emptySet(), undeclared, "${endings.setup}, $language: $story")
                        // «The capital» is one of them too, though it has no name here.
                        if ("capital" in story.body) assertTrue((case.holds + case.lacks).isNotEmpty(), "$story")
                    }
                }
            }
            // Nobody wins a draw, so it cannot ask for any city.
            for ((language, story) in endings.draw.orEmpty()) {
                assertEquals(emptySet(), citiesNamed(story, language, map), "$story")
            }
        }
    }

    @Test
    fun theCitiesOfATextAreFoundInBothLanguages() {
        val map = setup.map
        val found = { text: String, language: String ->
            citiesNamed(EndingStory("a", text), language, map).map { it.value }.toSet()
        }
        assertEquals(setOf("moscow", "paris"), found("París y Moscú siguen en pie.", "es"))
        assertEquals(setOf("moscow", "paris"), found("Paris and Moscow still stand.", "en"))
        assertEquals(setOf("le-havre", "suez"), found("The fleet leaves the canal for Le Havre.", "en"))
        assertEquals(emptySet(), found("El Reich pide el armisticio.", "es"))
    }

    /** Every way the winners can hold the cities the texts speak of gives a case true of it, tried in order. */
    @Test
    fun theChosenCaseIsAlwaysTrueOfTheBoard() {
        for (endings in real) {
            val session = NewGameModel.initial(library, endings.setup).start(seed = 1)
            val state = session.initialState
            val nations = session.context.catalog.nations
            val cities = endings.cases.flatMap { it.holds + it.lacks }.distinct()
            for (winners in Victory.coalitions(session.context)) {
                val own = nations.first { state.sideOfOrNull(it.id) in winners }.id
                val rival =
                    nations
                        .first { nation ->
                            (session.sides - winners.toSet()).any { it == state.sideOfOrNull(nation.id) }
                        }.id
                for (mask in 0 until (1 shl cities.size)) {
                    val held = cities.filterIndexed { index, _ -> mask and (1 shl index) != 0 }.toSet()
                    val owners = cities.associateWith { if (it in held) own else rival }
                    val board = state.copy(cityOwners = state.cityOwners + owners)
                    val expected =
                        endings.cases.firstOrNull {
                            it.winner in winners && held.containsAll(it.holds) && it.lacks.none(held::contains)
                        }
                    assertSame(expected, endings.caseOf(board, winners), "${endings.setup} $winners $held")
                }
            }
        }
    }

    private val setup = library.setups.first()
    private val city = setup.map.hexes.firstNotNullOf { it.city?.id }
    private val story = """{ "es": { "headline": "a", "body": "b" }, "en": { "headline": "c", "body": "d" } }"""

    private fun decode(
        setupId: String = setup.setup.id,
        winner: String = "axis",
        holds: String = city.value,
        won: String = story,
        version: Int = 1,
        picture: String = "defence_from_west",
    ): Endings =
        EndingsDefinition
            .decode(
                """
                { "formatVersion": $version, "setup": "$setupId",
                  "endings": [ { "winner": "$winner", "holds": ["$holds"], "won": $won, "lost": $story, "picture": "$picture" } ] }
                """,
            ).resolve(library)

    @Test
    fun aFileThatDoesNotFitTheDataIsRejected() {
        val valid = decode()
        assertEquals(Side.AXIS, valid.cases.single().winner)
        assertEquals(listOf(city), valid.cases.single().holds)
        assertNull(valid.draw)

        assertFailsWith<IllegalArgumentException> { decode(version = 2) }
        assertFailsWith<IllegalArgumentException> { decode(setupId = "nowhere") }
        assertFailsWith<IllegalArgumentException> { decode(winner = "nobody") }
        assertFailsWith<IllegalArgumentException> { decode(winner = "neutral") }
        assertFailsWith<IllegalArgumentException> { decode(holds = "atlantis") }
        assertFailsWith<IllegalArgumentException> { decode(won = """{ "es": { "headline": "a", "body": "b" } }""") }
        assertFailsWith<IllegalArgumentException> { decode(won = story.replace("\"c\"", "\" \"")) }
        for (unknown in listOf("parade", "advance", "defence")) {
            assertFailsWith<IllegalArgumentException> { decode(picture = unknown) }
        }
        assertFailsWith<IllegalArgumentException> { EndingsDefinition.decode("{") }
    }

    @Test
    fun everyDrawingIsReadByItsName() {
        for (picture in Picture.entries) {
            assertEquals(picture, decode(picture = picture.name.lowercase()).cases.single().picture)
        }
    }

    @Test
    fun aCityOutsideTheScenarioIsRejected() {
        val scenario = library.setups.first { it.setup.region != null }
        val played = ScenarioMap.crop(scenario.map, scenario.setup.region)
        val outside =
            scenario.map.hexes
                .mapNotNull { it.city?.id }
                .first { played.cityHex(it) == null }
        assertNotNull(scenario.map.cityHex(outside))

        assertFailsWith<IllegalArgumentException> { decode(setupId = scenario.setup.id, holds = outside.value) }
    }
}

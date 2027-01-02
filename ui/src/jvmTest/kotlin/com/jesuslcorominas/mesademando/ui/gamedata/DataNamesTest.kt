package com.jesuslcorominas.mesademando.ui.gamedata

import com.jesuslcorominas.mesademando.services.CrashReporter
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.SampleCampaign
import com.jesuslcorominas.mesademando.ui.board.loadBoardData
import com.jesuslcorominas.mesademando.ui.loadLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The files of `data/names/`: that they name everything the data name, and that they change nothing else. */
class DataNamesTest {
    private class RecordingCrashReporter : CrashReporter {
        val errors = mutableListOf<Throwable>()

        override fun recordException(error: Throwable) {
            errors += error
        }

        override fun log(message: String) = Unit

        override fun setKey(
            key: String,
            value: String,
        ) = Unit
    }

    private val library = GameLibrary.of(TestData.documents())
    private val files = TestData.nameFiles.mapValues { DataNames.decode(it.value) }

    /** The names the data carry, in the shape of a file of names. */
    private val own: DataNames =
        DataNames(
            formatVersion = 1,
            catalogs =
                library.setups.map { it.catalog }.associate { catalog ->
                    catalog.id to
                        DataNames.CatalogNames(catalog.name, catalog.nations.associate { it.id.value to it.name })
                },
            maps =
                library.setups.map { it.map }.associate { map ->
                    map.id to
                        DataNames.MapNames(
                            map.name,
                            map.territories.associate { it.id.value to it.name },
                            map.hexes.mapNotNull { it.city }.associate { it.id.value to it.name },
                        )
                },
            setups =
                library.setups.map { it.setup }.associate { setup ->
                    setup.id to
                        DataNames.SetupNames(
                            setup.name,
                            setup.description,
                            setup.specials.associate { it.id.value to it.name },
                        )
                },
            rulesets = library.setups.flatMap { it.presets }.associate { it.id to it.name },
        )

    /** Every name of [names] by the path of its id. */
    private fun paths(names: DataNames): Map<String, String?> =
        buildMap {
            for ((id, catalog) in names.catalogs) {
                put("catalogs/$id", catalog.name)
                catalog.nations.forEach { (nation, name) -> put("catalogs/$id/$nation", name) }
            }
            for ((id, map) in names.maps) {
                put("maps/$id", map.name)
                map.territories.forEach { (territory, name) -> put("maps/$id/territories/$territory", name) }
                map.cities.forEach { (city, name) -> put("maps/$id/cities/$city", name) }
            }
            for ((id, setup) in names.setups) {
                put("setups/$id", setup.name)
                setup.description?.let { put("setups/$id/description", it) }
                setup.specials.forEach { (special, name) -> put("setups/$id/$special", name) }
            }
            names.rulesets.forEach { (id, name) -> put("rulesets/$id", name) }
        }

    @Test
    fun everyIdOfTheDataHasItsNameAndNoOther() {
        assertTrue("en" in files)
        for ((language, names) in files) {
            assertEquals(paths(own).keys, paths(names).keys, language)
            assertTrue(paths(names).values.none { it.isNullOrBlank() }, language)
        }
    }

    /** The keys written twice in one object of [json]. Reading it keeps the last one without a word. */
    private fun repeatedKeys(json: String): List<String> {
        val repeated = mutableListOf<String>()
        val open = ArrayDeque<MutableSet<String>>()
        // Strings, whole and with the colon that makes them a key, and the braces outside them.
        for (token in Regex("\"((?:[^\"\\\\]|\\\\.)*)\"(\\s*:)?|[{}]").findAll(json)) {
            when {
                token.value == "{" -> open.addLast(mutableSetOf())
                token.value == "}" -> open.removeLast()
                token.groupValues[2].isNotEmpty() ->
                    if (!open.last().add(token.groupValues[1])) repeated += token.groupValues[1]
            }
        }
        check(open.isEmpty()) { "Unbalanced braces" }
        return repeated
    }

    @Test
    fun noIdIsWrittenTwice() {
        for ((language, text) in TestData.nameFiles) assertEquals(emptyList(), repeatedKeys(text), language)
    }

    @Test
    fun aRepeatedIdIsFoundHoweverTheFileIsWritten() {
        assertEquals(listOf("a"), repeatedKeys("""{ "x": { "a": "1", "b": "2", "a": "3" } }"""))
        assertEquals(listOf("a"), repeatedKeys("{\n  \"a\": \"1\",\n  \"a\"\n: \"2\"\n}"))
        assertEquals(emptyList(), repeatedKeys("""{ "x": { "a": "a" }, "y": { "a": "{ \\"a\\": 1, \\"a\\": 2 }" } }"""))
    }

    @Test
    fun aTerritoryCalledLikeItsNationStillIs() {
        for (language in files.keys) {
            val named = library.inLanguage(language)
            for ((before, after) in library.setups.zip(named.setups)) {
                for (territory in before.map.territories) {
                    val same = { of: PlayableSetup ->
                        of.map.territory(territory.id)!!.name == of.catalog.nation(territory.nation)!!.name
                    }
                    assertEquals(same(before), same(after), "$language: ${territory.id}")
                }
            }
        }
    }

    /** Named again with the names of the data, the library is the one of the data: nothing else is lost or moved. */
    @Test
    fun onlyTheNamesChange() {
        for ((language, names) in files) {
            val named = GameLibrary(library.withNames(mapOf(language to names)).inLanguage(language).setups)
            val back = named.withNames(mapOf("own" to own)).inLanguage("own")

            assertNotEquals(content(library), content(named), language)
            assertEquals(content(library), content(back), language)
        }
    }

    private fun content(library: GameLibrary): List<List<Any>> =
        library.setups.map { listOf(it.setup, it.catalog, it.map, it.presets) }

    @Test
    fun theSetupsStillShareTheirData() {
        val named = TestData.library().inLanguage("en")

        assertEquals(
            1,
            named.setups
                .map { System.identityHashCode(it.map) }
                .distinct()
                .size,
        )
        assertEquals(
            1,
            named.setups
                .map { System.identityHashCode(it.catalog) }
                .distinct()
                .size,
        )
    }

    @Test
    fun aLanguageWithNoFileKeepsTheDataAsTheyAre() {
        val library = TestData.library()

        for (language in listOf("", "xx")) assertSame(library, library.inLanguage(language))
        assertNotSame(library, library.inLanguage("en"))
    }

    @Test
    fun whatAFileDoesNotNameKeepsTheNameOfTheData() {
        val nation =
            library.setups
                .first()
                .catalog.nations
                .first()
        val catalog = library.setups.first().catalog
        val few =
            DataNames(
                1,
                catalogs = mapOf(catalog.id to DataNames.CatalogNames(nations = mapOf(nation.id.value to "X"))),
            )

        val named = library.withNames(mapOf("xx" to few)).inLanguage("xx")

        val nations =
            named.setups
                .first()
                .catalog.nations
        assertEquals(listOf("X") + catalog.nations.drop(1).map { it.name }, nations.map { it.name })
        assertEquals(library.setups.map { it.setup }, named.setups.map { it.setup })
        assertEquals(library.setups.map { it.map }, named.setups.map { it.map })
    }

    @Test
    fun aBrokenFileIsRejected() {
        assertEquals(DataNames(1), DataNames.decode("""{ "formatVersion": 1 }"""))
        for (broken in listOf(
            "{",
            """{ "formatVersion": 2 }""",
            """{ "formatVersion": 1, "rulesets": { "a": " " } }""",
            """{ "formatVersion": 1, "citys": {} }""",
        )) {
            assertFailsWith<IllegalArgumentException>(broken) { DataNames.decode(broken) }
        }
    }

    /** The library comes with its names or not at all: no screen can show it before they are there. */
    @Test
    fun theAppLoadsTheLibraryAlreadyWithItsNames() {
        val reporter = RecordingCrashReporter()

        val loaded = assertNotNull(runBlocking { loadLibrary(reporter) })

        assertEquals(content(TestData.library().inLanguage("en")), content(loaded.inLanguage("en")))
        assertEquals(content(library), content(loaded))
        assertTrue(reporter.errors.isEmpty())
    }

    @Test
    fun aBrokenFileIsReportedAndLeavesTheNamesOfTheData() {
        val reporter = RecordingCrashReporter()

        val loaded =
            runBlocking {
                loadLibrary(reporter, languages = { listOf("en", "xx") }) {
                    if (it == "xx") DataNames.decode("{") else files.getValue(it)
                }
            }

        assertNotNull(loaded)
        assertEquals(1, reporter.errors.size)
        assertEquals(content(library), content(loaded.inLanguage("xx")))
        assertNotEquals(content(library), content(loaded.inLanguage("en")))
    }

    @Test
    fun theSampleBoardAlsoGoesOnWithABrokenFile() {
        val reporter = RecordingCrashReporter()
        val ids = SampleCampaign.ids

        val named = runBlocking { loadBoardData(ids, "en", reporter) }
        assertTrue(reporter.errors.isEmpty())
        val broken = runBlocking { loadBoardData(ids, "en", reporter) { DataNames.decode("{") } }

        assertEquals(
            "Germany",
            named.context.catalog.nations
                .first()
                .name,
        )
        assertEquals(library.setups.first().catalog, broken.context.catalog)
        assertEquals(1, reporter.errors.size)
    }

    /** The news of the ends name the cities in English on their own: both have to call them the same. */
    @Test
    fun theNewsOfTheEndsCallTheCitiesTheSame() {
        val cities =
            files
                .getValue("en")
                .maps.values
                .flatMap { it.cities.entries }
        val news = File(System.getProperty("wwii.dataDir"), "endings").listFiles().orEmpty().map { it.readText() }
        val named = mutableSetOf<String>()
        for ((id, name) in cities) {
            val fromId = id.split('-').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
            if (news.any { Regex("(?<!\\p{L})${Regex.escape(fromId)}(?!\\p{L})").containsMatchIn(it) }) {
                assertEquals(fromId, name)
                named += id
            }
        }
        assertTrue(named.containsAll(listOf("paris", "moscow", "berlin")), "$named")
    }
}

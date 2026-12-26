package com.jesuslcorominas.mesademando.ui.gameover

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
        picture: String = "defence",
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
        assertEquals(Picture.DEFENCE, valid.cases.single().picture)

        assertFailsWith<IllegalArgumentException> { decode(version = 2) }
        assertFailsWith<IllegalArgumentException> { decode(setupId = "nowhere") }
        assertFailsWith<IllegalArgumentException> { decode(winner = "nobody") }
        assertFailsWith<IllegalArgumentException> { decode(winner = "neutral") }
        assertFailsWith<IllegalArgumentException> { decode(holds = "atlantis") }
        assertFailsWith<IllegalArgumentException> { decode(won = """{ "es": { "headline": "a", "body": "b" } }""") }
        assertFailsWith<IllegalArgumentException> { decode(won = story.replace("\"c\"", "\" \"")) }
        assertFailsWith<IllegalArgumentException> { decode(picture = "parade") }
        assertFailsWith<IllegalArgumentException> { EndingsDefinition.decode("{") }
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

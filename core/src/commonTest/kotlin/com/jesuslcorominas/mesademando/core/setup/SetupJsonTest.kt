package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SetupJsonTest {
    private val catalog = TestCatalogs.valid()

    private fun issuesOf(text: String): List<SetupIssue> =
        assertFailsWith<InvalidSetupException> { SetupJson.decode(text, catalog) }.issues

    @Test
    fun roundTrip() {
        val setup = TestSetups.valid()
        assertEquals(setup, SetupJson.decode(SetupJson.encode(setup), catalog))
        assertEquals(setup, SetupJson.decode(SetupJson.encode(setup, prettyPrint = true), catalog))
    }

    @Test
    fun encodingIsStableAndOmitsDefaults() {
        val setup = TestSetups.valid()
        val text = SetupJson.encode(setup)
        assertEquals(text, SetupJson.encode(SetupJson.decode(text, catalog)))
        assertFalse(""""naval":0""" in text)
        assertTrue(""""type":"key_city_bonus"""" in text)
        assertTrue(""""type":"controls_city"""" in text)
    }

    @Test
    fun aMinimalVersionTwoDocumentIsTheWholeCampaign() {
        val setup = SetupJson.decode(TestSetups.VALID_V2, catalog)

        assertEquals(1, setup.firstTurn)
        assertEquals(4, setup.lastTurn)
        assertNull(setup.region)
        assertNull(setup.activeNations)
        assertNull(setup.victory)
        assertTrue(setup.initialCityOwners.isEmpty())
        assertTrue(setup.initialStatus.isEmpty())
        assertNull(setup.description)
        assertFalse("description" in SetupJson.encode(setup))
    }

    @Test
    fun theDescriptionIsReadAndWritten() {
        val text = TestSetups.VALID_V2.replace("\"lastTurn\": 4,", "\"lastTurn\": 4, \"description\": \"Una línea.\",")
        val setup = SetupJson.decode(text, catalog)

        assertEquals("Una línea.", setup.description)
        assertEquals(setup, SetupJson.decode(SetupJson.encode(setup), catalog))
        assertTrue(""""description":"Una línea."""" in SetupJson.encode(setup))
    }

    @Test
    fun aBlankDescriptionIsMalformed() {
        val text = TestSetups.VALID_V2.replace("\"lastTurn\": 4,", "\"lastTurn\": 4, \"description\": \"  \",")
        assertIs<SetupIssue.MalformedDocument>(issuesOf(text).single())
    }

    @Test
    fun scenarioFieldsAreReadAndWritten() {
        val setup = SetupJson.decode(SCENARIO, catalog)

        assertEquals(2, setup.firstTurn)
        assertEquals(4, setup.lastTurn)
        assertEquals(listOf("AA", "BB", "BC").map(::TerritoryId), setup.region)
        assertEquals(listOf("AA", "BB", "CC").map(::NationId), setup.activeNations)
        assertEquals(mapOf(CityId("bravo-port") to NationId("AA")), setup.initialCityOwners)
        assertEquals(
            mapOf(NationId("BB") to StartingStatus(Side.WESTERN_ALLIES, atWar = true)),
            setup.initialStatus,
        )
        assertEquals(
            listOf(
                CityVictoryCondition.HoldAll(listOf(CityId("alfa-city"))),
                CityVictoryCondition.HoldAtLeastAtEnd(listOf(CityId("bravo-city"), CityId("bravo-port")), 1),
            ),
            setup.victory,
        )
        assertEquals(setup, SetupJson.decode(SetupJson.encode(setup), catalog))
        assertEquals(setup, SetupJson.decode(SetupJson.encode(setup, prettyPrint = true), catalog))
    }

    @Test
    fun aScenarioMajorityCanBeForSomeSides() {
        val text = SCENARIO.replace("\"minimum\": 1 }", "\"minimum\": 1, \"sides\": [\"axis\"] }")
        assertTrue(text != SCENARIO, "the replacement must apply")
        val setup = SetupJson.decode(text, catalog)

        assertEquals(
            CityVictoryCondition.HoldAtLeastAtEnd(
                listOf(CityId("bravo-city"), CityId("bravo-port")),
                1,
                setOf(Side.AXIS),
            ),
            setup.victory?.last(),
        )
        assertEquals(setup, SetupJson.decode(SetupJson.encode(setup), catalog))
    }

    @Test
    fun aNationGetsOneStartingStatus() {
        val twice =
            SCENARIO.replace(
                "\"nationStatus\": [",
                "\"nationStatus\": [ { \"nation\": \"BB\", \"side\": \"axis\", \"atWar\": false },",
            )

        assertEquals(listOf<SetupIssue>(SetupIssue.DuplicateNationStatus(NationId("BB"))), issuesOf(twice))
    }

    @Test
    fun invalidVictoryConditionsAreMalformed() {
        val text = SCENARIO.replace("\"minimum\": 1", "\"minimum\": 0")

        assertIs<SetupIssue.MalformedDocument>(issuesOf(text).single())
    }

    @Test
    fun missingVersion() {
        assertIs<SetupIssue.MalformedDocument>(issuesOf("""{ "id": "x" }""").single())
    }

    @Test
    fun notAnObject() {
        assertIs<SetupIssue.MalformedDocument>(issuesOf("[]").single())
        assertIs<SetupIssue.MalformedDocument>(issuesOf("{ nope").single())
    }

    @Test
    fun unknownKeysAreRejected() {
        val text = TestSetups.VALID_V2.replace("\"lastTurn\": 4,", "\"lastTurn\": 4, \"extra\": true,")
        assertIs<SetupIssue.MalformedDocument>(issuesOf(text).single())
    }

    @Test
    fun unknownSpecialTypeIsRejected() {
        val text = TestSetups.VALID.replace("\"type\": \"join_side\"", "\"type\": \"teleport\"")
        assertIs<SetupIssue.MalformedDocument>(issuesOf(text).single())
    }

    @Test
    fun invalidValuesAreMalformed() {
        val blankNation =
            TestSetups.VALID.replace(
                "{ \"nation\": \"BB\", \"territory\": \"BB\"",
                "{ \"nation\": \" \", \"territory\": \"BB\"",
            )
        assertIs<SetupIssue.MalformedDocument>(issuesOf(blankNation).single())
        val blankCity = TestSetups.VALID.replace("\"cityId\": \"colony-town\"", "\"cityId\": \"\"")
        assertIs<SetupIssue.MalformedDocument>(issuesOf(blankCity).single())
    }

    @Test
    fun validationIssuesPassThrough() {
        val text = TestSetups.VALID.replace("\"catalog\": \"test-small\"", "\"catalog\": \"other\"")
        assertEquals(listOf<SetupIssue>(SetupIssue.CatalogMismatch("other", "test-small")), issuesOf(text))
    }

    @Test
    fun issueMessagesAreReadable() {
        val e = assertFailsWith<InvalidSetupException> { SetupJson.decode("[]", catalog) }
        assertTrue(e.message!!.startsWith("Invalid game setup (1 issue(s))"))
    }

    private companion object {
        /** [TestSetups.VALID_V2] as a scenario that uses every scenario field. */
        val SCENARIO =
            TestSetups.VALID_V2.replace(
                "\"lastTurn\": 4,",
                """
                "firstTurn": 2, "lastTurn": 4,
                "region": ["AA", "BB", "BC"],
                "nations": ["AA", "BB", "CC"],
                "cityOwners": { "bravo-port": "AA" },
                "nationStatus": [ { "nation": "BB", "side": "western_allies", "atWar": true } ],
                "victory": [
                  { "type": "hold_all", "cities": ["alfa-city"] },
                  { "type": "hold_at_least_at_end", "cities": ["bravo-city", "bravo-port"], "minimum": 1 }
                ],
                """,
            )
    }
}

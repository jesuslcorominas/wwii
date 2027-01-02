package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Setups written in version 1 are still read, as the whole campaign, and written in version 2. */
class SetupJsonMigrationTest {
    private val catalog = TestCatalogs.valid()

    private fun issuesOf(text: String): List<SetupIssue> =
        assertFailsWith<InvalidSetupException> { SetupJson.decode(text, catalog) }.issues

    @Test
    fun versionOneReadsLikeTheSameDocumentInVersionTwo() {
        val v1 = SetupJson.decode(TestSetups.VALID, catalog)

        assertEquals(SetupJson.decode(TestSetups.VALID_V2, catalog), v1)
        assertEquals(1, v1.firstTurn)
        assertEquals(4, v1.lastTurn)
    }

    @Test
    fun versionOneIsWrittenAsVersionTwo() {
        val text = SetupJson.encode(SetupJson.decode(TestSetups.VALID, catalog))

        assertTrue(""""formatVersion":2""" in text)
        assertTrue(""""lastTurn":4""" in text)
        assertFalse(""""turns"""" in text)
        assertFalse(""""firstTurn"""" in text)
    }

    @Test
    fun versionOneHasNoScenarioFields() {
        for (key in listOf("firstTurn", "lastTurn", "region", "nations", "cityOwners", "nationStatus", "victory")) {
            val text = TestSetups.VALID.replace("\"turns\": 4,", "\"turns\": 4, \"$key\": null,")

            assertIs<SetupIssue.MalformedDocument>(issuesOf(text).single(), key)
        }
    }

    @Test
    fun versionTwoHasNoTurnsKey() {
        val text = TestSetups.VALID_V2.replace("\"lastTurn\": 4,", "\"lastTurn\": 4, \"turns\": 4,")

        assertIs<SetupIssue.MalformedDocument>(issuesOf(text).single())
    }

    @Test
    fun otherVersionsAreRejected() {
        for (version in listOf(0, 3)) {
            val text = TestSetups.VALID_V2.replace("\"formatVersion\": 2", "\"formatVersion\": $version")

            assertEquals(
                listOf<SetupIssue>(SetupIssue.UnsupportedFormatVersion(version, SetupJson.FORMAT_VERSION)),
                issuesOf(text),
            )
        }
    }
}

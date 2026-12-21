package com.jesuslcorominas.wwii.ui.gamedata

import com.jesuslcorominas.wwii.ui.TestData
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The data the app reads as resources are the files of `data/`, listed by the generated index. */
class ResourceGameDataTest {
    private val dataDir = File(System.getProperty("wwii.dataDir") ?: error("wwii.dataDir is not set"))

    private fun namesIn(folder: String) =
        dataDir
            .resolve(folder)
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .map { it.name }
            .sorted()

    @Test
    fun indexListsEveryDataFile() {
        val index = runBlocking { ResourceGameData.index() }
        assertEquals(namesIn("maps"), index.maps)
        assertEquals(namesIn("catalogs"), index.catalogs)
        assertEquals(namesIn("setup"), index.setup)
        assertEquals(namesIn("rulesets"), index.rulesets)
    }

    @Test
    fun resourcesHoldTheSameDocumentsAsTheRepo() {
        assertEquals(TestData.documents(), runBlocking { ResourceGameData.documents() })
    }

    @Test
    fun libraryFromResourcesOffersTheRealCampaign() {
        val library = runBlocking { ResourceGameData.library() }
        // Only the data the app ships, the campaign first and then the scenarios by their first turn: the test
        // scenario is not offered.
        assertEquals(
            listOf("europe-1939", "francia-1940", "norte-africa-1941", "barbarroja-1941"),
            library.setups.map { it.setup.id },
        )
    }
}

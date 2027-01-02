package com.jesuslcorominas.mesademando.ui

import com.jesuslcorominas.mesademando.ui.gamedata.DataNames
import com.jesuslcorominas.mesademando.ui.gameover.Endings
import com.jesuslcorominas.mesademando.ui.gameover.EndingsDefinition
import com.jesuslcorominas.mesademando.ui.newgame.GameDocuments
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import java.io.File

/** The real game data of the repo (`data/`), read as the app reads them: every file of each folder, by name. */
object TestData {
    private val dataDir: File by lazy {
        File(System.getProperty("wwii.dataDir") ?: error("wwii.dataDir is not set"))
    }

    private fun texts(folder: String): List<String> =
        dataDir
            .resolve(folder)
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .sortedBy { it.name }
            .map { it.readText() }

    private val testDataDir: File by lazy {
        File(System.getProperty("wwii.testDataDir") ?: error("wwii.testDataDir is not set"))
    }

    /** Id of the test scenario, which only the tests use (`data-test/setup/`). */
    const val TEST_SCENARIO = "prueba-frente-oeste"

    /** The text of the test scenario. */
    val testScenario: String by lazy { testDataDir.resolve("setup/$TEST_SCENARIO.json").readText() }

    /** The real data plus the test scenario, after the setups of the data. */
    fun withTestScenario(): GameDocuments = documents().let { it.copy(setups = it.setups + testScenario) }

    fun documents(): GameDocuments =
        GameDocuments(
            maps = texts("maps"),
            catalogs = texts("catalogs"),
            setups = texts("setup"),
            rulesets = texts("rulesets"),
        )

    /** The text of each file of names (`data/names/`) by language. */
    val nameFiles: Map<String, String> by lazy {
        dataDir
            .resolve("names")
            .listFiles()
            .orEmpty()
            .associate { it.nameWithoutExtension to it.readText() }
    }

    /** The real data with their names in every language, as the app loads them. */
    fun library(): GameLibrary =
        GameLibrary.of(documents()).withNames(nameFiles.mapValues { DataNames.decode(it.value) })

    /** The news of `data/endings/` by setup id, matched with [library]. */
    internal fun endings(library: GameLibrary): Map<String, Endings> =
        texts("endings").map { EndingsDefinition.decode(it).resolve(library) }.associateBy { it.setup }
}

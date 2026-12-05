package com.jesuslcorominas.wwii.ui

import com.jesuslcorominas.wwii.ui.newgame.GameDocuments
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

    fun documents(): GameDocuments =
        GameDocuments(
            maps = texts("maps"),
            catalogs = texts("catalogs"),
            setups = texts("setup"),
            rulesets = texts("rulesets"),
        )
}

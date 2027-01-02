package com.jesuslcorominas.mesademando.ui.gamedata

import com.jesuslcorominas.mesademando.ui.gameover.Endings
import com.jesuslcorominas.mesademando.ui.gameover.EndingsDefinition
import com.jesuslcorominas.mesademando.ui.newgame.GameDocuments
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialDefinition
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** `files/data/index.json`, written by the build: the files of each folder of `data/`, by name. */
@Serializable
internal data class DataIndex(
    val maps: List<String> = emptyList(),
    val catalogs: List<String> = emptyList(),
    val setup: List<String> = emptyList(),
    val rulesets: List<String> = emptyList(),
    val endings: List<String> = emptyList(),
    val names: List<String> = emptyList(),
)

/** Reads the game data the build copies into the Compose resources (`files/data/`). */
internal object ResourceGameData {
    private const val ROOT = "files/data"
    private const val JSON = ".json"
    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun text(path: String): String = Res.readBytes("$ROOT/$path").decodeToString()

    suspend fun index(): DataIndex = json.decodeFromString(text("index.json"))

    suspend fun documents(): GameDocuments {
        val index = index()

        suspend fun read(
            folder: String,
            names: List<String>,
        ) = names.map { text("$folder/$it") }
        return GameDocuments(
            maps = read("maps", index.maps),
            catalogs = read("catalogs", index.catalogs),
            setups = read("setup", index.setup),
            rulesets = read("rulesets", index.rulesets),
        )
    }

    suspend fun library(): GameLibrary = GameLibrary.of(documents())

    /** The languages of the files of `data/names/`: each file is called like the code of its language. */
    suspend fun languages(): List<String> = index().names.map { it.removeSuffix(JSON) }

    /** The names of the data in [language], one of [languages]; throws if the file is broken. */
    suspend fun names(language: String): DataNames = DataNames.decode(text("names/$language$JSON"))

    /** The news of the file [name] of `data/endings/`, matched with [library]; throws if they do not match. */
    suspend fun endings(
        name: String,
        library: GameLibrary,
    ): Endings = EndingsDefinition.decode(text("endings/$name")).resolve(library)

    /** The tutorial of the data, matched with [library]; throws if it is missing or does not match. */
    suspend fun tutorial(library: GameLibrary): Tutorial =
        TutorialDefinition.decode(text("tutorial/tutorial.json")).resolve(library)
}

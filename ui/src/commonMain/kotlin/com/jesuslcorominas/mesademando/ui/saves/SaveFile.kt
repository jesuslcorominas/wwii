package com.jesuslcorominas.mesademando.ui.saves

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * What the list of saved games shows of a game without reading it whole: when it was saved, the campaign
 * or scenario, the position and who plays. Ids, not names: the names come from the data when shown.
 */
@Serializable
internal data class SaveHeader(
    /** Version of this header; [SaveFile.HEADER_VERSION] is the only one read. */
    val headerVersion: Int,
    val id: String,
    /** Milliseconds since the epoch. */
    val savedAt: Long,
    val setup: String,
    /** Id of the preset the rules are based on. */
    val rules: String,
    val turn: Int,
    val phase: String,
    /**
     * Names of the sides the people at the device play and of those the AI plays, in the order of the catalog.
     */
    val yourSides: List<String>,
    val aiSides: List<String> = emptyList(),
    /** How many people play at the device: more than one in a hotseat game. Missing in headers saved before. */
    val players: Int = 1,
)

/**
 * The text of a saved game entry: its [SaveHeader] on the first line and the game (`GameJson`, always one
 * line) on the second. Both go in one entry, written at once, so the header never describes another game
 * than the one below it. See `docs/decisiones/0034-formato-de-partida-guardada.md`.
 */
internal object SaveFile {
    const val HEADER_VERSION = 1

    /** Extension of the entries of the storage. */
    const val EXTENSION = ".save"

    private val json = Json { ignoreUnknownKeys = false }

    fun encode(
        header: SaveHeader,
        game: String,
    ): String {
        require('\n' !in game) { "A game is encoded in one line" }
        return json.encodeToString(SaveHeader.serializer(), header) + "\n" + game
    }

    /** The header of [text], or null when it is not a header of [HEADER_VERSION]. */
    fun header(text: String): SaveHeader? =
        try {
            json
                .decodeFromString(SaveHeader.serializer(), text.substringBefore('\n'))
                .takeIf { it.headerVersion == HEADER_VERSION }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** The game of [text], or null when there is no second line. */
    fun game(text: String): String? = text.indexOf('\n').takeIf { it >= 0 }?.let { text.substring(it + 1) }
}

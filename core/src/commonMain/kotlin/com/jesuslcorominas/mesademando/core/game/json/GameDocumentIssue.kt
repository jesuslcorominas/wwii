package com.jesuslcorominas.mesademando.core.game.json

import com.jesuslcorominas.mesademando.core.game.SavedGame

/** A problem found while loading a game state or a saved game. */
sealed class GameDocumentIssue {
    abstract val message: String

    override fun toString(): String = message

    data class UnsupportedFormatVersion(
        val found: Int,
        val supported: Int,
    ) : GameDocumentIssue() {
        override val message get() = "Unsupported game formatVersion $found (supported: $supported)"
    }

    data class MalformedDocument(
        val detail: String,
    ) : GameDocumentIssue() {
        override val message get() = "Malformed game document: $detail"
    }
}

/** Outcome of [GameJson.readSavedGame], which never throws. */
sealed interface SavedGameReading {
    /** The game read; [migratedFrom] is the older format version it was read from, or null for the current one. */
    data class Read(
        val game: SavedGame,
        val migratedFrom: Int?,
    ) : SavedGameReading

    /** The text is not a saved game of a readable version: every problem found. */
    data class Unreadable(
        val issues: List<GameDocumentIssue>,
    ) : SavedGameReading
}

/** Thrown when a game document cannot be loaded. Lists every [issues] found. */
class InvalidGameDocumentException(
    val issues: List<GameDocumentIssue>,
) : IllegalArgumentException(
        "Invalid game document (${issues.size} issue(s)):\n" + issues.joinToString("\n") { "- ${it.message}" },
    )

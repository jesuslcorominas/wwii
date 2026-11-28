package com.jesuslcorominas.wwii.core.game.json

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

/** Thrown when a game document cannot be loaded. Lists every [issues] found. */
class InvalidGameDocumentException(
    val issues: List<GameDocumentIssue>,
) : IllegalArgumentException(
        "Invalid game document (${issues.size} issue(s)):\n" + issues.joinToString("\n") { "- ${it.message}" },
    )

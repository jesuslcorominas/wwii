package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What this device has played of a game and the server does not have yet: the submissions on their way, in order,
 * and the actions that can still be undone. They are kept in one text, so they are saved together.
 */
internal data class LocalPlay(
    /** Number of the last submission before the draft. */
    val after: Int = 0,
    val pending: List<Submission> = emptyList(),
    val draft: List<GameAction> = emptyList(),
) {
    val isEmpty: Boolean get() = pending.isEmpty() && draft.isEmpty()
}

/** What there was in the store. */
internal sealed interface SavedPlay {
    data class Found(
        val play: LocalPlay,
    ) : SavedPlay

    data object Nothing : SavedPlay

    /** The device could not read it: there may be something. */
    data object Failed : SavedPlay

    /** What there is cannot be used. */
    data object Unreadable : SavedPlay
}

/** The [LocalPlay] of the game [id] for [player], in [store]. */
internal class LocalPlayStore(
    private val store: OnlineStore,
    private val player: PlayerId,
    id: OnlineGameId,
) {
    private val key = "play.${id.value}"

    suspend fun load(): SavedPlay =
        when (val stored = store.read(player, key)) {
            StoredText.Nothing -> SavedPlay.Nothing
            StoredText.Failed -> SavedPlay.Failed
            is StoredText.Found -> decode(stored.text)?.let(SavedPlay::Found) ?: SavedPlay.Unreadable
        }

    /** Whether it is saved. */
    suspend fun save(play: LocalPlay): Boolean {
        if (!play.isEmpty) return store.write(player, key, encode(play))
        store.remove(player, key)
        return true
    }

    private fun encode(play: LocalPlay): String =
        JSON.encodeToString(
            LocalPlayDocument(
                formatVersion = FORMAT,
                after = play.after,
                pending = play.pending.map { it.toDto() },
                draft = GameJson.encodeActions(play.draft),
            ),
        )

    private fun decode(text: String): LocalPlay? =
        try {
            JSON.decodeFromString<LocalPlayDocument>(text).takeIf { it.formatVersion == FORMAT }?.let { document ->
                LocalPlay(
                    document.after,
                    document.pending.map { it.toDomain() },
                    GameJson.decodeActions(document.draft),
                )
            }
        } catch (_: IllegalArgumentException) {
            // What both readers throw for a text that is not theirs.
            null
        }

    private fun Submission.toDto() =
        PendingDto(
            number = number,
            kind = kind,
            actions = actions,
            over = next == Next.Over,
            nextPlayer = (next as? Next.Turn)?.player?.value,
            key = key,
        )

    private fun PendingDto.toDomain() =
        Submission(
            number = number,
            author = player,
            kind = kind,
            actions = actions,
            next = if (over) Next.Over else nextPlayer?.let { Next.Turn(PlayerId(it)) } ?: Next.Same,
            key = key,
        )

    private companion object {
        const val FORMAT = 1
        val JSON = Json
    }
}

@Serializable
private data class LocalPlayDocument(
    val formatVersion: Int,
    val after: Int,
    val pending: List<PendingDto>,
    val draft: String,
)

@Serializable
private data class PendingDto(
    val number: Int,
    val kind: SubmissionKind,
    val actions: String,
    val over: Boolean,
    val nextPlayer: String?,
    val key: String,
)

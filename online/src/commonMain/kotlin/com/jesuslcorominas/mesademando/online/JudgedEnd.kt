package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What came out of repeating a closed game: the result, the first illegal submission, or neither if it was closed
 * before its end. It depends only on the submissions, which do not change any more; what the document says can,
 * so the status is worked out again each time ([statusIn]).
 */
internal data class JudgedEnd(
    /** How many submissions there were. */
    val last: Int,
    val result: GameResult? = null,
    val illegal: IllegalMark? = null,
) {
    data class IllegalMark(
        val author: PlayerId,
        val number: Int,
    )

    /** The status of [game], by the rows of docs/online.md, section 7, or null if this is not about it as it is. */
    fun statusIn(game: OnlineGame): OnlineStatus? =
        when {
            !game.state.isOver -> null
            game.state == OnlineGameState.VOIDED -> OnlineStatus.Voided
            last != game.last -> null
            illegal != null ->
                if (game.state == OnlineGameState.INVALID) {
                    OnlineStatus.Invalid(illegal.author, illegal.number)
                } else {
                    OnlineStatus.IllegalSubmission(illegal.author, illegal.number)
                }
            result != null -> OnlineStatus.Finished(result)
            game.left != null -> OnlineStatus.Left(game.left, closedLegalGame = false)
            game.state == OnlineGameState.INVALID && game.closedBy != null ->
                OnlineStatus.Left(game.closedBy, closedLegalGame = true)
            else -> null
        }
}

/** The [JudgedEnd] of each closed game of [player], in [store]. */
internal class JudgedEndStore(
    private val store: OnlineStore,
    private val player: PlayerId,
) {
    /** Null if there is none that can be used: the game is judged when it is opened. */
    suspend fun load(id: OnlineGameId): JudgedEnd? =
        when (val stored = store.read(player, keyOf(id))) {
            is StoredText.Found -> decode(stored.text)
            StoredText.Nothing, StoredText.Failed -> null
        }

    suspend fun save(
        id: OnlineGameId,
        end: JudgedEnd,
    ): Boolean = store.write(player, keyOf(id), Json.encodeToString(end.toDto()))

    private fun keyOf(id: OnlineGameId) = "verdict.${id.value}"

    private fun decode(text: String): JudgedEnd? =
        try {
            Json.decodeFromString<JudgedEndDocument>(text).takeIf { it.formatVersion == FORMAT }?.toDomain()
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun JudgedEnd.toDto() =
        JudgedEndDocument(
            formatVersion = FORMAT,
            last = last,
            won = (result as? GameResult.Won)?.let { WonDto(it.sides, it.reason, it.turn) },
            drawn = (result as? GameResult.Drawn)?.let { DrawnDto(it.turn, it.reason) },
            illegal = illegal?.let { IllegalDto(it.author.value, it.number) },
        )

    private fun JudgedEndDocument.toDomain() =
        JudgedEnd(
            last = last,
            result =
                won?.let { GameResult.Won(it.sides, it.reason, it.turn) }
                    ?: drawn?.let { GameResult.Drawn(it.turn, it.reason) },
            illegal = illegal?.let { JudgedEnd.IllegalMark(PlayerId(it.author), it.number) },
        )

    private companion object {
        const val FORMAT = 1
    }
}

@Serializable
private data class JudgedEndDocument(
    val formatVersion: Int,
    val last: Int,
    val won: WonDto?,
    val drawn: DrawnDto?,
    val illegal: IllegalDto?,
)

@Serializable
private data class WonDto(
    val sides: List<Side>,
    val reason: VictoryReason,
    val turn: Int,
)

@Serializable
private data class DrawnDto(
    val turn: Int,
    val reason: DrawReason,
)

@Serializable
private data class IllegalDto(
    val author: String,
    val number: Int,
)

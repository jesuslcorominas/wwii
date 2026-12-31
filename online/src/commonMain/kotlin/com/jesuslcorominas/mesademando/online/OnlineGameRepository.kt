package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import kotlinx.coroutines.flow.Flow

/**
 * The online games as they are stored: it reads and writes, and never runs the engine nor judges anything. No
 * function throws, except for the cancellation of its coroutine. The ones that write also succeed when what they
 * do was already done, so repeating them is safe (docs/online.md, section 3).
 */
interface OnlineGameRepository {
    /** Games of the signed-in player that are not over. */
    fun observeOpenGames(): Flow<OnlineResult<List<OnlineGame>>>

    /** Finished ones, newest first, in pages of 20. */
    suspend fun closedGames(after: OnlineGame? = null): OnlineResult<List<OnlineGame>>

    /**
     * If the room is deleted it emits `Failure(RoomNotFound)` and ends. If it can no longer be read, because
     * somebody else took the last seat, it emits `Failure(RoomFull)` and ends.
     */
    fun observeGame(id: OnlineGameId): Flow<OnlineResult<OnlineGame>>

    /**
     * Submissions [number] + 1 to [last], in order and read from the server, never from the cache. Success only
     * if none is missing; otherwise `NoConnection`. [last] comes from a game that is not `fromCache`.
     */
    suspend fun submissionsAfter(
        id: OnlineGameId,
        number: Int,
        last: Int,
    ): OnlineResult<List<Submission>>

    /**
     * [id] comes from the caller, who has already saved it with the half of the seed: repeating it is safe.
     * The code is generated here; if it is taken, another one is tried.
     */
    suspend fun create(
        id: OnlineGameId,
        setup: OnlineGameSetup,
        name: String,
        seedHash: String,
    ): OnlineResult<OnlineGame>

    suspend fun find(code: GameCode): OnlineResult<OnlineGame>

    suspend fun join(
        id: OnlineGameId,
        name: String,
        seedHalf: String,
    ): OnlineResult<Unit>

    suspend fun leave(id: OnlineGameId): OnlineResult<Unit>

    suspend fun closeRoom(id: OnlineGameId): OnlineResult<Unit>

    suspend fun start(
        id: OnlineGameId,
        seedHalf: String,
    ): OnlineResult<Unit>

    /** Success also when a submission with the same number and key is already in. */
    suspend fun submit(
        id: OnlineGameId,
        submission: Submission,
    ): OnlineResult<Unit>

    suspend fun abandon(id: OnlineGameId): OnlineResult<Unit>

    suspend fun dismiss(
        id: OnlineGameId,
        absent: PlayerId,
    ): OnlineResult<Unit>

    suspend fun voidOutdated(id: OnlineGameId): OnlineResult<Unit>

    suspend fun invalidate(
        id: OnlineGameId,
        submission: Int,
    ): OnlineResult<Unit>

    suspend fun forgetName(id: OnlineGameId): OnlineResult<Unit>

    /** `config/online`. */
    suspend fun requiredCompat(): OnlineResult<Int>
}

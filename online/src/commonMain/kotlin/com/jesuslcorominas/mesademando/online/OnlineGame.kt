package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.jvm.JvmInline

@JvmInline
value class OnlineGameId(
    val value: String,
)

@JvmInline
value class GameCode(
    val value: String,
)

enum class OnlineGameState { WAITING, READY, PLAYING, FINISHED, ABANDONED, VOIDED, INVALID }

enum class DiceModel { SEED, RIVAL_VALUES }

/** Mirrors `games/{id}`. Times are epoch milliseconds. */
data class OnlineGame(
    val id: OnlineGameId,
    val setup: OnlineGameSetup,
    val code: GameCode,
    val createdAt: Long,
    val seats: List<PlayerId>,
    val names: Map<PlayerId, String?>,
    val seedHash: String,
    val seeds: Map<PlayerId, String>,
    val state: OnlineGameState,
    val last: Int,
    val turn: PlayerId?,
    val turnStartedAt: Long?,
    val missed: Map<PlayerId, Int>,
    val left: PlayerId?,
    val closedBy: PlayerId?,
    val about: Int?,
    val updatedAt: Long,
    /** Read from the local cache: it may be out of date, so nothing is judged nor sent from it. */
    val fromCache: Boolean,
)

/** What is agreed on creation and never changes. */
data class OnlineGameSetup(
    val scenario: String,
    val ruleset: String,
    val players: Int,
    val sides: Map<Side, Int>,
    val firstSeat: Int,
    val deadlineMinutes: Int,
    val maxMissed: Int,
    val roomDays: Int,
    val compat: Int,
    val dice: DiceModel,
)

package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId

/**
 * The status of [game], already started, for [me] (docs/online.md, section 11). [verdict] is null while there is none, and
 * [canVoid], while it is not known whether an older game can be closed without a winner.
 */
internal fun statusOf(
    game: OnlineGame?,
    me: PlayerId,
    verdict: Verdict?,
    appCompat: Int,
    canVoid: Boolean?,
): OnlineStatus =
    when {
        game == null -> OnlineStatus.Loading
        game.state == OnlineGameState.VOIDED -> OnlineStatus.Voided
        game.setup.compat != appCompat ->
            when {
                game.state.isOver -> OnlineStatus.Unverifiable
                game.setup.compat > appCompat -> OnlineStatus.UpdateApp
                else -> OnlineStatus.OlderVersion(canVoid == true)
            }
        else ->
            when (verdict) {
                null -> OnlineStatus.Loading
                Verdict.Voided -> OnlineStatus.Voided
                Verdict.Unverifiable -> OnlineStatus.Unverifiable
                is Verdict.Invalid ->
                    if (game.state == OnlineGameState.INVALID) {
                        OnlineStatus.Invalid(verdict.cause.author, verdict.cause.number)
                    } else {
                        OnlineStatus.IllegalSubmission(verdict.cause.author, verdict.cause.number)
                    }
                is Verdict.Finished -> OnlineStatus.Finished(verdict.result)
                is Verdict.Abandoned -> OnlineStatus.Left(verdict.loser, closedLegalGame = false)
                is Verdict.ClosedLegalGame -> OnlineStatus.Left(verdict.loser, closedLegalGame = true)
                is Verdict.InPlay -> turnOf(game, me, verdict)
            }
    }

private fun turnOf(
    game: OnlineGame,
    me: PlayerId,
    verdict: Verdict.InPlay,
): OnlineStatus {
    val player = verdict.state?.let { game.playerOf(it.activeSide) } ?: return OnlineStatus.Loading
    return if (player == me) OnlineStatus.YourTurn else OnlineStatus.RivalTurn(player)
}

/**
 * The status of the room [game] for [me]: the first row that applies of docs/online.md, section 11.
 *
 * @param half only looked at if it is the one that is missing.
 * @param tried what has come out of starting it from here.
 */
internal fun roomStatusOf(
    game: OnlineGame,
    me: PlayerId,
    half: RoomHalf,
    appCompat: Int,
    now: Long,
    tried: RoomTry?,
): OnlineStatus =
    when {
        me !in game.seats -> if (game.fromCache) OnlineStatus.Loading else OnlineStatus.RoomClosed
        game.isExpired(now) || tried?.hasExpired == true -> OnlineStatus.RoomExpired
        game.setup.compat > appCompat || tried?.needsUpdate == true -> OnlineStatus.UpdateApp
        game.setup.compat < appCompat -> OnlineStatus.OlderVersion(canVoid = false)
        game.seats.first() != me -> OnlineStatus.WaitingForStart
        game.state == OnlineGameState.WAITING -> OnlineStatus.WaitingForRival
        half != RoomHalf.MISSING -> OnlineStatus.Starting
        // It may have started, and that is why the half is not here any more.
        game.fromCache -> OnlineStatus.Loading
        else -> OnlineStatus.CannotStartHere
    }

/** The status in the list of a game being played, with what the document says: it has not been judged. */
internal fun statusInList(
    game: OnlineGame,
    me: PlayerId,
    appCompat: Int,
): OnlineStatus =
    when {
        game.setup.compat > appCompat -> OnlineStatus.UpdateApp
        game.setup.compat < appCompat -> OnlineStatus.OlderVersion(canVoid = false)
        game.turn == null -> OnlineStatus.Loading
        game.turn == me -> OnlineStatus.YourTurn
        else -> OnlineStatus.RivalTurn(game.turn)
    }

package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId

/**
 * The status of [game] for [me] (docs/online.md, section 11). [verdict] is null while there is none, and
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
        game == null || game.state.isRoom -> OnlineStatus.Loading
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

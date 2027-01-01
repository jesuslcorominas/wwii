package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId

/** How a game stands, always from its replay and never from what the document says (docs/online.md, section 7). */
sealed interface Verdict {
    /** Closed because of its version, without a winner. */
    data object Voided : Verdict

    /** This app cannot repeat the game: nobody is blamed. */
    data object Unverifiable : Verdict

    /** Not valid, without a winner: [cause] says which submission, whose and why. */
    data class Invalid(
        val cause: GameReplay.Illegal,
    ) : Verdict

    /** The engine ended the game, at [state]. */
    data class Finished(
        val result: GameResult,
        val state: GameState,
    ) : Verdict

    /** [loser] left the game. */
    data class Abandoned(
        val loser: PlayerId,
    ) : Verdict

    /** [loser] closed as not valid a game where everything was legal: it counts as leaving it. */
    data class ClosedLegalGame(
        val loser: PlayerId,
    ) : Verdict

    /** Nothing has ended it. [state] is null while it has not started. */
    data class InPlay(
        val state: GameState?,
    ) : Verdict
}

/**
 * The verdict of [game] for an app of compatibility [appCompat]: the first row that applies of the table of
 * docs/online.md, section 7. Pure: every app gets the same one from the same data.
 *
 * [submissions] are those read from the server; the ones after `last` do not count yet. If one is missing, or
 * [game] comes from the cache, there is no verdict but [OnlineError.NoConnection]: nobody is blamed for it.
 * [engineFor] gives the engine of a scenario and a ruleset, or null if the app does not have them; it is only
 * called for a game of the same compatibility.
 */
fun verdict(
    game: OnlineGame,
    submissions: List<Submission>,
    appCompat: Int = ONLINE_COMPAT,
    engineFor: (OnlineGameSetup) -> GameEngine?,
): OnlineResult<Verdict> {
    if (game.state == OnlineGameState.VOIDED) return OnlineResult.Success(Verdict.Voided)
    if (game.setup.compat != appCompat) return OnlineResult.Success(Verdict.Unverifiable)
    // Dice, scenario, ruleset or sides this app does not know are like another version: nobody is blamed.
    val engine = engineFor(game.setup)
    if (engine == null || game.setup.dice != DiceModel.SEED || !game.setup.fits(engine)) {
        return OnlineResult.Success(Verdict.Unverifiable)
    }

    val played = submissions.filter { it.number <= game.last }.sortedBy { it.number }
    if (game.fromCache || played.map { it.number } != (1..game.last).toList()) {
        return OnlineResult.Failure(OnlineError.NoConnection)
    }
    if (game.state == OnlineGameState.WAITING || game.state == OnlineGameState.READY) {
        return OnlineResult.Success(Verdict.InPlay(state = null))
    }
    val start = initialState(game, engine) ?: return OnlineResult.Success(Verdict.Unverifiable)
    return OnlineResult.Success(
        when (val replay = replay(game, played, engine, start)) {
            is GameReplay.Illegal -> Verdict.Invalid(replay)
            is GameReplay.Legal -> verdictOfLegal(game, replay.state)
        },
    )
}

/** The rows that are left when every submission of [game] is legal and they take it to [state]. */
internal fun verdictOfLegal(
    game: OnlineGame,
    state: GameState,
): Verdict {
    val result = state.result
    val closedBy = game.closedBy
    return when {
        result != null -> Verdict.Finished(result, state)
        game.left != null -> Verdict.Abandoned(game.left)
        game.state == OnlineGameState.INVALID && closedBy != null -> Verdict.ClosedLegalGame(closedBy)
        else -> Verdict.InPlay(state)
    }
}

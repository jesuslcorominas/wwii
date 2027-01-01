package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.PlayerId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * The online games of [player] in this device. There is one for each session, and it is used from the main
 * thread.
 *
 * @param engineFor gives the engine of a scenario and a ruleset, or null if the app does not have them. It does
 * not throw.
 * @param scope has to outlive the screens: turning the device or leaving the game does not stop what is being sent.
 * @param clock the time of the device, in epoch milliseconds. It only warns: the server decides.
 * @param randomHex gives 32 hexadecimal digits that cannot be guessed.
 */
class OnlineGames(
    private val repository: OnlineGameRepository,
    private val player: PlayerId,
    private val store: OnlineStore,
    private val engineFor: suspend (OnlineGameSetup) -> GameEngine?,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clock: () -> Long,
    private val randomHex: () -> String = ::secureHex,
) {
    private val matches = mutableMapOf<OnlineGameId, OnlineMatch>()

    /** Changed only by the tests, to have games of other versions. */
    internal var appCompat = ONLINE_COMPAT

    /** Changed only by the tests, to get there without a thousand submissions. */
    internal var maxSubmissions = MAX_SUBMISSIONS

    /** The game [id], followed from now on. It is the same one until [OnlineMatch.close]. */
    fun match(id: OnlineGameId): OnlineMatch {
        val previous = matches[id]
        if (previous != null && previous.isOpen) return previous
        val compat = appCompat
        val most = maxSubmissions
        return OnlineMatch(id, player, scope, dispatcher, previous) { shown, children, post ->
            MatchLoop(
                id = id,
                me = player,
                repository = repository,
                saved = LocalPlayStore(store, player, id),
                engineFor = engineFor,
                clock = clock,
                randomHex = randomHex,
                appCompat = compat,
                maxSubmissions = most,
                children = children,
                shown = shown,
                post = post,
            )
        }.also { matches[id] = it }
    }
}

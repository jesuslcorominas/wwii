package com.jesuslcorominas.wwii.ui.navigation

import androidx.compose.runtime.mutableStateListOf
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.ui.newgame.GameSession

/** The screens of the app outside the board's own dialogs. See `docs/diseno/navegacion.md`. */
sealed interface Destination {
    data object Splash : Destination

    data object MainMenu : Destination

    data object NewGame : Destination

    /** A game being played: the board once it is in, a placeholder until then. */
    data class Game(
        val session: GameSession,
    ) : Destination

    /** The end of [session], with the state it ended in. */
    data class GameOver(
        val session: GameSession,
        val finalState: GameState,
    ) : Destination

    data object Settings : Destination

    data object Credits : Destination
}

/**
 * Back stack of the app. «Back» goes to the previous destination; the game and its end always go back to
 * the main menu, and nothing goes back from the main menu or the splash (there the system closes the
 * app). The stack is not restored after the process dies: saving games is a later issue.
 */
class Navigator(
    start: Destination = Destination.Splash,
) {
    private val stack = mutableStateListOf(start)

    val current: Destination get() = stack.last()

    val backStack: List<Destination> get() = stack.toList()

    /** Whether [back] has somewhere to go. */
    val canGoBack: Boolean get() = stack.size > 1

    /** The splash is over: the main menu becomes the root. */
    fun splashFinished() = resetTo(Destination.MainMenu)

    fun openNewGame() = push(Destination.NewGame)

    fun openSettings() = push(Destination.Settings)

    fun openCredits() = push(Destination.Credits)

    /** A new game starts: it sits right on the main menu, so «back» never returns to its setup. */
    fun startGame(session: GameSession) = resetTo(Destination.MainMenu, Destination.Game(session))

    /** The game ended: its end replaces it, on the main menu. */
    fun gameOver(
        session: GameSession,
        finalState: GameState,
    ) = resetTo(Destination.MainMenu, Destination.GameOver(session, finalState))

    fun backToMainMenu() = resetTo(Destination.MainMenu)

    /** Goes to the previous destination. Returns false, doing nothing, when there is none. */
    fun back(): Boolean {
        if (!canGoBack) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    private fun push(destination: Destination) {
        if (current != destination) stack.add(destination)
    }

    private fun resetTo(vararg destinations: Destination) {
        stack.clear()
        stack.addAll(destinations)
    }
}

package com.jesuslcorominas.mesademando.ui.navigation

import androidx.compose.runtime.mutableStateListOf
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.saves.ResumedGame
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial as TutorialData

/** The screens of the app outside the board's own dialogs. See `docs/diseno/navegacion.md`. */
sealed interface Destination {
    data object Splash : Destination

    data object MainMenu : Destination

    data object NewGame : Destination

    /** The list of saved games. */
    data object SavedGames : Destination

    /** The saved game [id] being read and replayed before its board opens (mock `CargaPartida`). */
    data class LoadGame(
        val id: String,
    ) : Destination

    /**
     * A game being played, saved as the entry [saveId]: [log] is the game as it was loaded, or null for a new
     * game, which starts with its automatic deployment.
     */
    data class Game(
        val session: GameSession,
        val saveId: String,
        val log: PlayLog? = null,
    ) : Destination

    /** The guided game of [tutorial] being played in [session]. It is never saved. */
    data class Tutorial(
        val session: GameSession,
        val tutorial: TutorialData,
    ) : Destination

    /** The end of [session], with the state it ended in and the cities the winners took in the last turn. */
    data class GameOver(
        val session: GameSession,
        val finalState: GameState,
        val takenLastTurn: List<CityId> = emptyList(),
    ) : Destination

    data object Settings : Destination

    data object Credits : Destination

    /** The rulebook, from the main menu. */
    data object Rulebook : Destination
}

/**
 * Back stack of the app. «Back» goes to the previous destination; the game and its end always go back to
 * the main menu, and nothing goes back from the main menu or the splash (there the system closes the
 * app). In the game, «back» opens the game menu first ([BackDispatcher]). The stack is not restored after
 * the process dies: «Continue» on the main menu takes the last saved game back.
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

    fun openRulebook() = push(Destination.Rulebook)

    fun openSavedGames() = push(Destination.SavedGames)

    /** Reads the saved game [id]; «back» returns to where it was asked from. */
    fun loadGame(id: String) = push(Destination.LoadGame(id))

    /**
     * A new game starts, saved as [saveId]: it sits right on the main menu, so «back» never returns to its
     * setup.
     */
    fun startGame(
        session: GameSession,
        saveId: String,
    ) = resetTo(Destination.MainMenu, Destination.Game(session, saveId))

    /** A saved game, read, goes on: right on the main menu, like a new one. */
    fun resumeGame(game: ResumedGame) = resetTo(Destination.MainMenu, Destination.Game(game.session, game.id, game.log))

    /** The guided game starts, right on the main menu like any other game. */
    fun startTutorial(
        session: GameSession,
        tutorial: TutorialData,
    ) = resetTo(Destination.MainMenu, Destination.Tutorial(session, tutorial))

    /** The game ended: its end replaces it, on the main menu. */
    fun gameOver(
        session: GameSession,
        finalState: GameState,
        takenLastTurn: List<CityId> = emptyList(),
    ) = resetTo(Destination.MainMenu, Destination.GameOver(session, finalState, takenLastTurn))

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

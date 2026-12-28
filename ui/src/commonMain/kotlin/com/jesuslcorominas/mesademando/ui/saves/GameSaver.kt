package com.jesuslcorominas.mesademando.ui.saves

import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What happens to the entry of a game after a step of it. */
enum class AutoSaveAction {
    /** A phase ended (the turn, the side or the phase changed): the game is saved. */
    SAVE,

    /** The game is over: its entry goes, as a finished game cannot be played on. */
    DELETE,

    /** A step inside a phase: nothing is written. */
    NOTHING,
    ;

    companion object {
        /** What to do after the game went from [before] to [after]. */
        fun of(
            before: GameState,
            after: GameState,
        ): AutoSaveAction =
            when {
                after.isOver -> DELETE
                before.position != after.position -> SAVE
                else -> NOTHING
            }
    }
}

/** Last outcome of saving the game being played, for the game menu. */
sealed interface SaveStatus {
    /** Nothing saved yet in this session of play (a game just loaded keeps the entry it came from). */
    data object NotYet : SaveStatus

    data class Saved(
        val at: Long,
    ) : SaveStatus

    data class Failed(
        val problem: SaveProblem,
    ) : SaveStatus
}

/**
 * Saves the game [session] being played as the entry [id] of [saves], off the main thread: encoding and
 * writing a whole game take time. The writes run one after another in the order asked, on [dispatcher], so
 * a later save never lands before an earlier one.
 *
 * The writes do not belong to the screen: Android may destroy it right after the save asked when the app leaves
 * the foreground, and that save still has to land. The screen calls [close] when it goes, which lets what was
 * asked finish and then ends the queue.
 */
class GameSaver(
    private val saves: SavedGames,
    private val id: String,
    private val session: GameSession,
    scope: CoroutineScope = CoroutineScope(Job()),
    dispatcher: CoroutineDispatcher = SavesDispatcher,
) {
    private val state = MutableStateFlow<SaveStatus>(SaveStatus.NotYet)

    val status: StateFlow<SaveStatus> = state.asStateFlow()

    private sealed interface Task {
        val done: CompletableDeferred<Unit>

        class Save(
            val game: SavedGame,
            val state: GameState,
            override val done: CompletableDeferred<Unit>,
        ) : Task

        class Delete(
            override val done: CompletableDeferred<Unit>,
        ) : Task
    }

    private val queue = Channel<Task>(Channel.UNLIMITED)

    init {
        scope.launch(dispatcher) {
            for (task in queue) {
                try {
                    run(task)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Saving is never worth a crash nor a dead queue: the menu shows that the game was not
                    // saved, and the next saves still run.
                    state.value = SaveStatus.Failed(SaveProblem.StorageFailed)
                } finally {
                    task.done.complete(Unit)
                }
            }
        }
    }

    private fun run(task: Task) {
        when (task) {
            is Task.Save ->
                state.value =
                    when (val outcome = saves.save(id, session, task.game, task.state)) {
                        is SaveOutcome.Saved -> SaveStatus.Saved(outcome.at)
                        is SaveOutcome.Failed -> SaveStatus.Failed(outcome.problem)
                    }
            is Task.Delete -> saves.delete(id)
        }
    }

    /** Acts on a step of the game from [before] to [after] ([AutoSaveAction]). */
    fun onStep(
        before: GameState,
        after: GameState,
        game: SavedGame,
    ) {
        when (AutoSaveAction.of(before, after)) {
            AutoSaveAction.SAVE -> save(game, after)
            AutoSaveAction.DELETE -> delete()
            AutoSaveAction.NOTHING -> Unit
        }
    }

    /** Saves [game], which has got to [state]; completes when written (or failed). */
    fun save(
        game: SavedGame,
        state: GameState,
    ): Deferred<Unit> = enqueue { Task.Save(game, state, it) }

    /** Deletes the entry of the game; completes when done. */
    fun delete(): Deferred<Unit> = enqueue { Task.Delete(it) }

    /** Takes nothing more: what was asked so far is still written, and what is asked later completes undone. */
    fun close() {
        queue.close()
    }

    private fun enqueue(task: (CompletableDeferred<Unit>) -> Task): Deferred<Unit> {
        val done = CompletableDeferred<Unit>()
        if (queue.trySend(task(done)).isFailure) done.complete(Unit)
        return done
    }
}

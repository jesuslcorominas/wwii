package com.jesuslcorominas.mesademando.ui.saves

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.PlayerSeats
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.json.GameDocumentIssue
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.json.SavedGameReading
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RulesDescription
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.newgame.AiDifficulty
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlin.random.Random
import kotlin.time.Clock

/**
 * Where the saved games are read and written: off the main thread and one at a time, in the order asked, in the
 * whole app. When the screen of a game is destroyed and the game is opened again, the last write of the old
 * screen is over before the game is listed, read, deleted or written by the new one.
 */
internal val SavesDispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)

/** What the list shows of a saved game that can be loaded, with the names taken from the data. */
data class SaveSummary(
    val id: String,
    val savedAt: Long,
    val setupName: String,
    val rulesName: String,
    val turn: Int,
    val turns: Int,
    val yourSides: List<Side>,
    val aiSides: List<Side>,
    /** How many people play at the device: more than one in a hotseat game. */
    val players: Int = 1,
)

/** An entry of the list of saved games. */
sealed interface SaveEntry {
    val id: String

    data class Loadable(
        val summary: SaveSummary,
    ) : SaveEntry {
        override val id get() = summary.id
    }

    /** An entry that cannot be loaded; [savedAt] when its header could be read. */
    data class Unloadable(
        override val id: String,
        val problem: SaveProblem,
        val savedAt: Long? = null,
    ) : SaveEntry
}

/** A saved game ready to be played again: its entry, the session and the game replayed up to where it was. */
class ResumedGame(
    val id: String,
    val session: GameSession,
    val log: PlayLog,
)

/** Outcome of [SavedGames.load]. */
sealed interface LoadOutcome {
    data class Loaded(
        val game: ResumedGame,
    ) : LoadOutcome

    data class Failed(
        val problem: SaveProblem,
    ) : LoadOutcome
}

/** Outcome of [SavedGames.save]. */
sealed interface SaveOutcome {
    data class Saved(
        val at: Long,
    ) : SaveOutcome

    data class Failed(
        val problem: SaveProblem,
    ) : SaveOutcome
}

/**
 * The saved games of this device, one entry per game in a [SaveStorage]. Each entry is a header and the game
 * in `GameJson` ([SaveFile]); listing reads only the headers, loading decodes and replays the game. Nothing
 * here throws: a damaged entry is [SaveEntry.Unloadable] with its [SaveProblem]. Saving and loading encode,
 * decode and replay whole games: the app calls them on [SavesDispatcher].
 */
class SavedGames(
    private val storage: SaveStorage,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val random: Random = Random.Default,
) {
    /** A new id for a game, not used by any entry. */
    fun newId(): String {
        val taken = ids().toSet()
        while (true) {
            val id = (1..ID_LENGTH).map { ID_CHARS[random.nextInt(ID_CHARS.length)] }.joinToString("")
            if (id !in taken) return id
        }
    }

    /** Every entry, the most recently saved first; entries that cannot be loaded go last. */
    fun list(library: GameLibrary): List<SaveEntry> =
        ids()
            .map { id -> entry(id, library) }
            .sortedWith(compareByDescending<SaveEntry> { it.savedAt() ?: Long.MIN_VALUE }.thenBy { it.id })

    /** The most recently saved game that can be loaded, if any. */
    fun latest(library: GameLibrary): SaveSummary? =
        list(library).firstNotNullOfOrNull { (it as? SaveEntry.Loadable)?.summary }

    /**
     * Saves [game] (its initial state and actions) as the entry [id], with the seats and the AI profile of
     * [session]; [state] is where [game] has got to, for the header.
     */
    fun save(
        id: String,
        session: GameSession,
        game: SavedGame,
        state: GameState,
    ): SaveOutcome {
        require(isId(id)) { "Invalid save id" }
        val at = now()
        val header =
            SaveHeader(
                headerVersion = SaveFile.HEADER_VERSION,
                id = id,
                savedAt = at,
                setup = state.setupId,
                rules = session.rules.base.id,
                turn = state.turn,
                phase = state.phase.value,
                yourSides = session.sides.filter { it in session.yourSides }.map { it.name },
                aiSides = sidesOf(session, GameSession.AI),
                players = session.humanPlayers.size,
            )
        val body = GameJson.encodeSavedGame(game.copy(seats = session.seats, aiProfile = session.aiProfileId))
        return when (val written = storage.write(id + SaveFile.EXTENSION, SaveFile.encode(header, body))) {
            is StorageResult.Ok -> SaveOutcome.Saved(at)
            is StorageResult.Failed ->
                SaveOutcome.Failed(if (written.full) SaveProblem.StorageFull else SaveProblem.StorageFailed)
        }
    }

    /** Reads the entry [id] and replays its game. */
    fun load(
        id: String,
        library: GameLibrary,
    ): LoadOutcome =
        // The entry comes from outside the app: whatever the engine or the data throw on a damaged game, it
        // is a damaged game, not a crash.
        try {
            loadOrFail(id, library)
        } catch (_: IllegalArgumentException) {
            LoadOutcome.Failed(SaveProblem.MalformedGame)
        } catch (_: IllegalStateException) {
            LoadOutcome.Failed(SaveProblem.MalformedGame)
        }

    private fun loadOrFail(
        id: String,
        library: GameLibrary,
    ): LoadOutcome {
        val text =
            when (val read = read(id)) {
                is Read.Text -> read.text
                is Read.Problem -> return LoadOutcome.Failed(read.problem)
            }
        if (SaveFile.header(text) == null) return LoadOutcome.Failed(SaveProblem.UnreadableHeader)
        val game =
            when (val reading = GameJson.readSavedGame(SaveFile.game(text).orEmpty())) {
                is SavedGameReading.Read -> reading.game
                is SavedGameReading.Unreadable -> return LoadOutcome.Failed(problemOf(reading.issues))
            }
        val session =
            when (val restored = restore(library, game)) {
                is Restored.Session -> restored.session
                is Restored.Problem -> return LoadOutcome.Failed(restored.problem)
            }
        return when (val replay = GameEngine(session.context).replay(game)) {
            // The log replays the game again from the start; the engine is pure, so it gets the same state.
            is ReplayResult.Completed ->
                LoadOutcome.Loaded(ResumedGame(id, session, PlayLog.of(session.context, game.initial, game.actions)))
            is ReplayResult.Failed -> LoadOutcome.Failed(SaveProblem.ReplayRejected(replay.index))
        }
    }

    fun delete(id: String): StorageResult<Unit> =
        if (isId(id)) storage.delete(id + SaveFile.EXTENSION) else StorageResult.Ok(Unit)

    private fun ids(): List<String> =
        when (val names = storage.names()) {
            is StorageResult.Ok ->
                names.value
                    .filter { it.endsWith(SaveFile.EXTENSION) }
                    .map { it.removeSuffix(SaveFile.EXTENSION) }
                    .filter(::isId)
            is StorageResult.Failed -> emptyList()
        }

    private fun entry(
        id: String,
        library: GameLibrary,
    ): SaveEntry {
        val text =
            when (val read = read(id)) {
                is Read.Text -> read.text
                is Read.Problem -> return SaveEntry.Unloadable(id, read.problem)
            }
        val header =
            SaveFile.header(text)?.takeIf { it.id == id }
                ?: return SaveEntry.Unloadable(id, SaveProblem.UnreadableHeader)
        if (SaveFile.game(text).isNullOrEmpty()) {
            return SaveEntry.Unloadable(id, SaveProblem.MalformedGame, header.savedAt)
        }
        val playable =
            library.setups.firstOrNull { it.setup.id == header.setup }
                ?: return SaveEntry.Unloadable(id, SaveProblem.UnknownSetup(header.setup), header.savedAt)
        val yourSides =
            header.yourSides.map {
                sideOf(it)
                    ?: return SaveEntry.Unloadable(id, SaveProblem.UnreadableHeader, header.savedAt)
            }
        val aiSides =
            header.aiSides.map {
                sideOf(it)
                    ?: return SaveEntry.Unloadable(id, SaveProblem.UnreadableHeader, header.savedAt)
            }
        return SaveEntry.Loadable(
            SaveSummary(
                id = id,
                savedAt = header.savedAt,
                setupName = playable.setup.name,
                rulesName = playable.presets.firstOrNull { it.id == header.rules }?.name ?: header.rules,
                turn = header.turn,
                turns = playable.setup.lastTurn,
                yourSides = yourSides,
                aiSides = aiSides,
                players = header.players,
            ),
        )
    }

    private fun read(id: String): Read =
        when (val read = storage.read(id + SaveFile.EXTENSION)) {
            is StorageResult.Ok -> read.value?.let(Read::Text) ?: Read.Problem(SaveProblem.Missing)
            is StorageResult.Failed -> Read.Problem(SaveProblem.StorageFailed)
        }

    private sealed interface Read {
        data class Text(
            val text: String,
        ) : Read

        data class Problem(
            val problem: SaveProblem,
        ) : Read
    }

    private fun SaveEntry.savedAt(): Long? =
        when (this) {
            is SaveEntry.Loadable -> summary.savedAt
            is SaveEntry.Unloadable -> savedAt
        }

    companion object {
        private const val ID_LENGTH = 16
        private const val ID_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"

        /** Whether [id] has the shape of a save id; anything else in the storage is ignored. */
        fun isId(id: String): Boolean = id.length == ID_LENGTH && id.all { it in ID_CHARS }

        private fun sidesOf(
            session: GameSession,
            player: PlayerId,
        ): List<String> {
            val sides = session.seats.sidesOf(player)
            return session.sides.filter { it in sides }.map { it.name }
        }

        private fun sideOf(name: String): Side? = Side.entries.firstOrNull { it.name == name }

        private fun problemOf(issues: List<GameDocumentIssue>): SaveProblem =
            issues
                .firstNotNullOfOrNull { (it as? GameDocumentIssue.UnsupportedFormatVersion)?.found }
                ?.let(SaveProblem::UnsupportedVersion)
                ?: SaveProblem.MalformedGame

        /** The session of [game] from the data of [library], or why it cannot be rebuilt. */
        internal fun restore(
            library: GameLibrary,
            game: SavedGame,
        ): Restored {
            val initial = game.initial
            val playable =
                library.setups.firstOrNull { it.matches(initial) }
                    ?: return Restored.Problem(SaveProblem.UnknownSetup(initial.setupId))
            if (initial.rulesetId != StandardRuleset.ID) return Restored.Problem(SaveProblem.InvalidContext)
            val context =
                try {
                    GameContext(playable.map, playable.catalog, playable.setup, StandardRuleset(initial.rules))
                } catch (_: IllegalArgumentException) {
                    return Restored.Problem(SaveProblem.InvalidContext)
                }
            val seats = game.seats ?: PlayerSeats(mapOf(GameSession.YOU to playable.sides.toSet()))
            return Restored.Session(
                GameSession(
                    context = context,
                    initialState = initial,
                    seats = seats,
                    aiProfileId = game.aiProfile ?: AiDifficulty.NORMAL.profileId,
                    rules = RulesDescription.of(initial.rules, playable.presets),
                    sides = playable.sides,
                ),
            )
        }

        private fun PlayableSetup.matches(state: GameState): Boolean =
            setup.id == state.setupId && catalog.id == state.catalogId && map.id == state.mapId
    }
}

/** Result of [SavedGames.restore]. */
internal sealed interface Restored {
    data class Session(
        val session: GameSession,
    ) : Restored

    data class Problem(
        val problem: SaveProblem,
    ) : Restored
}

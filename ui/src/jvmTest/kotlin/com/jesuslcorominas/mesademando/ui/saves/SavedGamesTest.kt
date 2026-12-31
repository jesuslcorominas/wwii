package com.jesuslcorominas.mesademando.ui.saves

import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.newgame.AiDifficulty
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedGamesTest {
    private val library = GameLibrary.of(TestData.documents())
    private val storage = InMemorySaveStorage()
    private var clock = 1_000L
    private val saves = SavedGames(storage, now = { clock }, random = Random(7))

    private fun session(
        preset: String? = null,
        seed: Long = 1939,
    ): GameSession {
        val initial = NewGameModel.initial(library)
        val model = preset?.let(initial::selectPreset) ?: initial
        val second = model.setup.sides[1]
        return model.selectSeat(second, Seat.AI).selectDifficulty(AiDifficulty.HARD).start(seed)
    }

    /** A game of [session] deployed and played to the end of the first campaign phase. */
    private fun played(session: GameSession): PlayLog {
        val deployment = AutoDeployment.actions(session.context, session.initialState)
        var log = PlayLog.of(session.context, session.initialState, deployment)
        val step = log.apply(GameAction.EndPhase(log.state.activeSide))
        log = assertIs<PlayLog.Step.Applied>(step).log
        return log
    }

    private fun save(
        id: String,
        session: GameSession,
        log: PlayLog,
    ) = saves.save(id, session, log.saved, log.state)

    @Test
    fun aSavedGameLoadsAndReplaysByteByByte() {
        for (preset in library.setups.first().presets) {
            val session = session(preset.id)
            val log = played(session)
            val id = saves.newId()

            assertIs<SaveOutcome.Saved>(save(id, session, log))
            val resumed = assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game

            assertEquals(id, resumed.id)
            assertEquals(log.actions, resumed.log.actions)
            assertEquals(session.seats, resumed.session.seats)
            assertEquals(session.aiProfileId, resumed.session.aiProfileId)
            assertEquals(session.rules, resumed.session.rules)
            assertEquals(session.sides, resumed.session.sides)
            val replayed = resumed.log
            assertEquals(GameJson.encodeState(log.state), GameJson.encodeState(replayed.state), preset.id)
            assertEquals(
                GameJson.encodeSavedGame(log.saved.copy(seats = session.seats, aiProfile = session.aiProfileId)),
                GameJson.encodeSavedGame(replayed.saved.copy(seats = session.seats, aiProfile = session.aiProfileId)),
            )
        }
    }

    @Test
    fun theListShowsWhenWhatAndWhoMostRecentFirst() {
        val first = session(seed = 1)
        val second = session(seed = 2)
        val older = saves.newId()
        val newer = saves.newId()
        save(older, first, played(first))
        clock = 5_000L
        save(newer, second, PlayLog.of(second.context, second.initialState))

        val entries = saves.list(library).map { assertIs<SaveEntry.Loadable>(it).summary }

        assertEquals(listOf(newer, older), entries.map { it.id })
        val summary = entries.last()
        val playable = library.setups.first()
        assertEquals(1_000L, summary.savedAt)
        assertEquals(playable.setup.name, summary.setupName)
        assertEquals(first.rules.base.name, summary.rulesName)
        assertEquals(1, summary.turn)
        assertEquals(playable.setup.lastTurn, summary.turns)
        assertEquals(first.sides.filter { it in first.yourSides }, summary.yourSides)
        assertEquals(first.sides.filter { it !in first.yourSides }, summary.aiSides)
        assertEquals(0, entries.first().turn)
        assertEquals(newer, saves.latest(library)?.id)
    }

    @Test
    fun savingAgainReplacesTheEntryOfTheGame() {
        val session = session()
        val id = saves.newId()
        save(id, session, PlayLog.of(session.context, session.initialState))
        clock = 2_000L
        save(id, session, played(session))

        val entry = assertIs<SaveEntry.Loadable>(saves.list(library).single())
        assertEquals(2_000L, entry.summary.savedAt)
        assertEquals(1, entry.summary.turn)
    }

    @Test
    fun deletingRemovesTheEntry() {
        val session = session()
        val id = saves.newId()
        save(id, session, played(session))

        saves.delete(id)

        assertTrue(saves.list(library).isEmpty())
        assertNull(saves.latest(library))
        assertEquals(LoadOutcome.Failed(SaveProblem.Missing), saves.load(id, library))
    }

    @Test
    fun damagedEntriesCannotBeLoadedAndNeverThrow() {
        val session = session()
        val log = played(session)
        val good = saves.newId()
        save(good, session, log)
        val text = (storage.read(good + SaveFile.EXTENSION) as StorageResult.Ok).value!!
        val header = text.substringBefore('\n')
        val game = text.substringAfter('\n')
        val replayed = log.saved.copy(actions = log.actions + GameAction.EndPhase(Side.NEUTRAL))

        val cases =
            mapOf(
                "garbage" to SaveProblem.UnreadableHeader,
                "" to SaveProblem.UnreadableHeader,
                header.replace("\"headerVersion\":1", "\"headerVersion\":2") + "\n" + game to
                    SaveProblem.UnreadableHeader,
                header to SaveProblem.MalformedGame,
                header + "\n" + game.replace("\"formatVersion\":10", "\"formatVersion\":11") to
                    SaveProblem.UnsupportedVersion(11),
                header + "\n" + game.dropLast(20) to SaveProblem.MalformedGame,
                header + "\n" + GameJson.encodeSavedGame(replayed) to SaveProblem.ReplayRejected(log.actions.size),
                header + "\n" + game.replace("\"setup\":\"europe-1939\"", "\"setup\":\"gone\"") to
                    SaveProblem.UnknownSetup("gone"),
            )
        for ((damaged, problem) in cases) {
            val id = saves.newId()
            storage.write(id + SaveFile.EXTENSION, damaged.replace(good, id))

            assertEquals(LoadOutcome.Failed(problem), saves.load(id, library), damaged.take(80))
            storage.delete(id + SaveFile.EXTENSION)
        }
    }

    @Test
    fun damagedEntriesAreListedAsUnloadable() {
        val session = session()
        val good = saves.newId()
        save(good, session, played(session))
        val broken = saves.newId()
        storage.write(broken + SaveFile.EXTENSION, "not a save")
        val noGame = saves.newId()
        val header = (storage.read(good + SaveFile.EXTENSION) as StorageResult.Ok).value!!.substringBefore('\n')
        storage.write(noGame + SaveFile.EXTENSION, header.replace(good, noGame))
        val unknown = saves.newId()
        storage.write(
            unknown + SaveFile.EXTENSION,
            header.replace(good, unknown).replace("europe-1939", "gone") + "\n{}",
        )
        storage.write("notes.txt", "ignored")
        storage.write("UPPERCASE1234567.save", "ignored")

        val entries = saves.list(library).associateBy { it.id }

        assertEquals(setOf(good, broken, noGame, unknown), entries.keys)
        assertIs<SaveEntry.Loadable>(entries.getValue(good))
        assertEquals(SaveProblem.UnreadableHeader, assertIs<SaveEntry.Unloadable>(entries.getValue(broken)).problem)
        assertEquals(SaveProblem.MalformedGame, assertIs<SaveEntry.Unloadable>(entries.getValue(noGame)).problem)
        assertEquals(
            SaveProblem.UnknownSetup("gone"),
            assertIs<SaveEntry.Unloadable>(entries.getValue(unknown)).problem,
        )
        assertEquals(good, saves.latest(library)?.id)
    }

    @Test
    fun aFailedWriteIsReportedAndKeepsTheOldEntry() {
        val session = session()
        val failing =
            object : SaveStorage by storage {
                override fun write(
                    name: String,
                    text: String,
                ): StorageResult<Unit> = StorageResult.Failed("disk full")
            }

        val outcome = SavedGames(failing).save(saves.newId(), session, played(session).saved, played(session).state)

        assertEquals(SaveOutcome.Failed(SaveProblem.StorageFailed), outcome)
        assertTrue(saves.list(library).isEmpty())
    }

    @Test
    fun aStorageThatCannotListShowsNoGames() {
        val failing =
            object : SaveStorage by storage {
                override fun names(): StorageResult<List<String>> = StorageResult.Failed("denied")
            }

        assertTrue(SavedGames(failing).list(library).isEmpty())
    }

    @Test
    fun aVersion8GameLoadsWithEverySideForThePerson() {
        val game = javaClass.getResource("/saves/europe-1939-v8.json")!!.readText().trim()
        val session = session()
        val id = saves.newId()
        save(id, session, PlayLog.of(session.context, session.initialState))
        val header = (storage.read(id + SaveFile.EXTENSION) as StorageResult.Ok).value!!.substringBefore('\n')
        storage.write(id + SaveFile.EXTENSION, header + "\n" + game)

        val resumed = assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game

        assertEquals(resumed.session.sides.toSet(), resumed.session.yourSides)
        assertEquals(AiDifficulty.NORMAL.profileId, resumed.session.aiProfileId)
        assertEquals(4, resumed.log.actions.size)
        val read = GameJson.decodeSavedGame(game)
        assertEquals(
            GameJson.encodeState(
                assertIs<ReplayResult.Completed>(GameEngine(resumed.session.context).replay(read)).state,
            ),
            GameJson.encodeState(resumed.log.state),
        )
    }

    @Test
    fun aHotseatGameKeepsItsPlayersAndTheirSides() {
        val model = NewGameModel.initial(library)
        val sides = model.setup.sides
        val session = model.selectSeat(sides[1], Seat.Player(2)).start(seed = 26)
        val log = played(session)
        val id = saves.newId()
        assertIs<SaveOutcome.Saved>(save(id, session, log))

        val resumed = assertIs<LoadOutcome.Loaded>(saves.load(id, library)).game
        assertEquals(session.seats, resumed.session.seats)
        assertEquals(setOf(sides[0]), resumed.session.seats.sidesOf(GameSession.YOU))
        assertEquals(setOf(sides[1]), resumed.session.seats.sidesOf(GameSession.playerId(2)))
        assertTrue(resumed.session.isHotseat)
        assertEquals(log.actions, resumed.log.actions)

        val summary = assertIs<SaveEntry.Loadable>(saves.list(library).single()).summary
        assertEquals(2, summary.players)
        assertEquals(sides.take(2), summary.yourSides)
        assertEquals(sides.drop(2), summary.aiSides)
    }

    @Test
    fun aHeaderSavedBeforeHotseatHasOnePlayer() {
        val session = session()
        val id = saves.newId()
        save(id, session, played(session))
        val text = (storage.read(id + SaveFile.EXTENSION) as StorageResult.Ok).value!!
        // A game of one person writes no `players`, as every header did before hotseat.
        assertTrue("\"players\"" !in text.substringBefore('\n'))
        storage.write(
            id + SaveFile.EXTENSION,
            text.replaceFirst("\"aiSides\"", "\"players\":3,\"aiSides\""),
        )
        assertEquals(3, assertIs<SaveEntry.Loadable>(saves.list(library).single()).summary.players)
        storage.write(id + SaveFile.EXTENSION, text)

        val summary = assertIs<SaveEntry.Loadable>(saves.list(library).single()).summary
        assertEquals(1, summary.players)
        assertEquals(session.sides.filter { it in session.yourSides }, summary.yourSides)
        assertIs<LoadOutcome.Loaded>(saves.load(id, library))
    }

    @Test
    fun idsAreNewAndOfTheirShape() {
        val ids = List(20) { saves.newId() }

        assertTrue(ids.all(SavedGames::isId))
        assertEquals(ids.size, ids.toSet().size)
    }
}

package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.game.TestGames.AA_A1
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L1
import com.jesuslcorominas.mesademando.core.game.TestGames.AA_L2
import com.jesuslcorominas.mesademando.core.game.TestGames.ACTIONS
import com.jesuslcorominas.mesademando.core.game.json.GameDocumentIssue
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.json.InvalidGameDocumentException
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GameJsonTest {
    private val engine = TestGames.engine()

    private val midGame: GameState =
        assertIs<ReplayResult.Completed>(engine.replay(engine.start(Long.MIN_VALUE + 5), ACTIONS))
            .state
            .withCounter(AA_A1, CounterLocation.Aboard(AA_L1))

    @Test
    fun stateRoundTrip() {
        assertEquals(midGame, GameJson.decodeState(GameJson.encodeState(midGame)))
        assertEquals(midGame, GameJson.decodeState(GameJson.encodeState(midGame, prettyPrint = true)))
    }

    @Test
    fun everyLocationRoundTrips() {
        val state =
            midGame
                .withCounter(AA_L1, CounterLocation.OnMap(HexCoord(-3, 7)))
                .withCounter(AA_L2, CounterLocation.Eliminated)
                .withCounter(TestGames.AA_L3, CounterLocation.Reserve)

        assertEquals(state, GameJson.decodeState(GameJson.encodeState(state)))
    }

    @Test
    fun encodingIsStable() {
        val reordered =
            midGame.copy(
                counters =
                    midGame.counters.entries
                        .reversed()
                        .associate { it.key to it.value },
            )

        assertEquals(GameJson.encodeState(midGame), GameJson.encodeState(reordered))
    }

    @Test
    fun seedAndGeneratorTravelAsText() {
        val text = GameJson.encodeState(midGame)

        assertTrue("\"seed\":\"${Long.MIN_VALUE + 5}\"" in text, text)
        assertTrue("\"rng\":\"${midGame.rng.value}\"" in text, text)
    }

    @Test
    fun replayOfADecodedSavedGameGivesTheSameState() {
        val start = engine.start(seed = 2026)
        val played = assertIs<ReplayResult.Completed>(engine.replay(start, ACTIONS)).state

        val loaded = GameJson.decodeSavedGame(GameJson.encodeSavedGame(SavedGame(start, ACTIONS)))

        assertEquals(SavedGame(start, ACTIONS), loaded)
        assertEquals(played, assertIs<ReplayResult.Completed>(engine.replay(loaded)).state)
    }

    @Test
    fun aLostTurnReplaysTheSameFromJson() {
        val start = engine.start(seed = 2026)
        val actions = ACTIONS.take(8) + GameAction.LoseTurn(Side.AXIS) + GameAction.LoseTurn(Side.WESTERN_ALLIES)
        val played = assertIs<ReplayResult.Completed>(engine.replay(start, actions)).state

        val text = GameJson.encodeSavedGame(SavedGame(start, actions))

        assertTrue("{\"type\":\"lose_turn\",\"side\":\"axis\"}" in text, text)
        assertEquals(TurnPosition(2, Side.AXIS, TestRuleset.MOVEMENT), played.position)
        assertEquals(
            played,
            assertIs<ReplayResult.Completed>(engine.replay(GameJson.decodeSavedGame(text))).state,
        )
    }

    @Test
    fun everyActionRoundTrips() {
        val actions =
            listOf(
                GameAction.EndPhase(Side.USSR),
                GameAction.LoseTurn(Side.USSR),
                GameAction.PlaceCounter(Side.AXIS, AA_L1, HexCoord(1, 2)),
                GameAction.MoveCounter(Side.AXIS, AA_L1, listOf(HexCoord(1, 2), HexCoord(2, 2))),
                GameAction.DeclareCombat(Side.WESTERN_ALLIES, listOf(HexCoord(0, 0)), listOf(AA_L1, AA_L2)),
                GameAction.Embark(Side.NEUTRAL, AA_L1, AA_A1),
            )
        val game = SavedGame(engine.start(1), actions)

        assertEquals(game, GameJson.decodeSavedGame(GameJson.encodeSavedGame(game, prettyPrint = true)))
    }

    @Test
    fun unsupportedVersionIsRejected() {
        // Version 1 had no rules config, version 2 no turn order, version 3 no movement log, version 4 no
        // combat log, version 5 no transport log, version 6 no game result and version 7 no advance after
        // combat; there are no such games outside the tests, so they are not migrated. Version 11 is unknown.
        for (version in listOf(1, 2, 3, 4, 5, 6, 7, 11)) {
            val text = GameJson.encodeState(midGame).replace("\"formatVersion\":10", "\"formatVersion\":$version")

            val error = assertFailsWith<InvalidGameDocumentException> { GameJson.decodeState(text) }

            assertEquals(listOf(GameDocumentIssue.UnsupportedFormatVersion(version, 10)), error.issues)
        }
    }

    @Test
    fun malformedDocumentsAreRejected() {
        val valid = GameJson.encodeState(midGame)
        val broken =
            listOf(
                "not json",
                "[]",
                "{}",
                """{"formatVersion":10}""",
                valid.replace("\"seed\":\"", "\"seed\":\"x"),
                valid.replace("\"phase\":\"movement\"", "\"phase\":\" \""),
                valid.replace("\"formatVersion\":10", "\"formatVersion\":10,\"extra\":true"),
                valid.replace("\"type\":\"reserve\"", "\"type\":\"limbo\""),
                valid.replace("\"turn\":1", "\"turn\":-3"),
                valid.replace(ORDER, "\"turnOrder\":[]"),
                valid.replace(ORDER, "\"turnOrder\":[\"axis\",\"axis\"]"),
                valid.replace(ORDER, "\"turnOrder\":[\"axis\",\"neutral\"]"),
                valid.replace("$ORDER,", ""),
            )

        for (text in broken) {
            assertTrue(text != valid, "the replacement must apply")
            val error = assertFailsWith<InvalidGameDocumentException>(text) { GameJson.decodeState(text) }
            assertIs<GameDocumentIssue.MalformedDocument>(error.issues.single(), text)
        }
    }

    @Test
    fun repeatedEntriesAreRejected() {
        val valid = GameJson.encodeState(midGame)
        val first = Regex("""\{"id":"AA-A01","location":\{[^}]*\}\}""").find(valid)!!.value
        val duplicated = valid.replace(first, "$first,$first")

        assertFailsWith<InvalidGameDocumentException> { GameJson.decodeState(duplicated) }
    }

    @Test
    fun aStateIsNotASavedGame() {
        assertFailsWith<InvalidGameDocumentException> { GameJson.decodeSavedGame(GameJson.encodeState(midGame)) }
    }

    private companion object {
        const val ORDER = "\"turnOrder\":[\"axis\",\"western_allies\"]"
    }
}

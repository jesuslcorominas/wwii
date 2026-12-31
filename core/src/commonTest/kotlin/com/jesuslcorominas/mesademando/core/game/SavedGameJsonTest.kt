package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.game.TestGames.ACTIONS
import com.jesuslcorominas.mesademando.core.game.json.GameDocumentIssue
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.json.SavedGameReading
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedGameJsonTest {
    private val engine = TestGames.engine()

    private val seats =
        PlayerSeats(
            mapOf(
                PlayerId("local") to setOf(Side.AXIS),
                PlayerId("ai") to setOf(Side.WESTERN_ALLIES, Side.USSR),
            ),
        )

    private val game = SavedGame(engine.start(2026), ACTIONS, seats, aiProfile = "hard")

    @Test
    fun seatsAndAiProfileRoundTrip() {
        val read = assertIs<SavedGameReading.Read>(GameJson.readSavedGame(GameJson.encodeSavedGame(game)))

        assertEquals(game, read.game)
        assertNull(read.migratedFrom)
        assertEquals(game, GameJson.decodeSavedGame(GameJson.encodeSavedGame(game, prettyPrint = true)))
    }

    @Test
    fun seatsAreEncodedInAStableOrder() {
        val text = GameJson.encodeSavedGame(game)

        assertTrue(
            """"seats":[{"player":"ai","sides":["western_allies","ussr"]},{"player":"local","sides":["axis"]}]""" in
                text,
            text,
        )
        assertTrue("\"aiProfile\":\"hard\"" in text, text)
        assertTrue("\"formatVersion\":10" in text, text)
    }

    @Test
    fun aGameWithoutSeatsLeavesThemOut() {
        val text = GameJson.encodeSavedGame(SavedGame(engine.start(2026), ACTIONS))

        assertTrue("seats" !in text && "aiProfile" !in text, text)
    }

    @Test
    fun aVersion8GameIsReadAndReplaysTheSame() {
        val read = assertIs<SavedGameReading.Read>(GameJson.readSavedGame(SAVED_GAME_V8))

        assertEquals(8, read.migratedFrom)
        assertEquals(SavedGame(engine.start(2026), ACTIONS), read.game)
        assertNull(read.game.seats)
        assertNull(read.game.aiProfile)
        assertEquals(
            assertIs<ReplayResult.Completed>(engine.replay(engine.start(2026), ACTIONS)).state,
            assertIs<ReplayResult.Completed>(engine.replay(read.game)).state,
        )
    }

    @Test
    fun anOldGameIsWrittenBackAsVersion10() {
        for (text in listOf(SAVED_GAME_V8, SAVED_GAME_V9)) {
            val read = assertIs<SavedGameReading.Read>(GameJson.readSavedGame(text))

            assertTrue("\"formatVersion\":10" in GameJson.encodeSavedGame(read.game))
        }
    }

    @Test
    fun aVersion9GameIsReadAndEndsTheSame() {
        val read = assertIs<SavedGameReading.Read>(GameJson.readSavedGame(SAVED_GAME_V9))

        assertEquals(9, read.migratedFrom)
        assertEquals(game, read.game)
        assertEquals(
            GameJson.decodeState(SAVED_GAME_V9_END),
            assertIs<ReplayResult.Completed>(engine.replay(read.game)).state,
        )
    }

    @Test
    fun unknownVersionsAreUnreadableWithoutThrowing() {
        val valid = GameJson.encodeSavedGame(game)
        for (version in listOf(0, 7, 11, 99)) {
            val text = valid.replace("\"formatVersion\":10", "\"formatVersion\":$version")

            val reading = assertIs<SavedGameReading.Unreadable>(GameJson.readSavedGame(text))

            assertEquals(listOf(GameDocumentIssue.UnsupportedFormatVersion(version, 10)), reading.issues)
        }
    }

    @Test
    fun malformedGamesAreUnreadableWithoutThrowing() {
        val valid = GameJson.encodeSavedGame(game)
        val broken =
            listOf(
                "",
                "not json",
                "[]",
                "{}",
                """{"formatVersion":"10"}""",
                valid.dropLast(10),
                valid.replace("\"aiProfile\":\"hard\"", "\"aiProfile\":\" \""),
                valid.replace("\"player\":\"ai\"", "\"player\":\"local\""),
                valid.replace("\"sides\":[\"axis\"]", "\"sides\":[]"),
                valid.replace("\"sides\":[\"axis\"]", "\"sides\":[\"axis\",\"axis\"]"),
                valid.replace("\"sides\":[\"axis\"]", "\"sides\":[\"ussr\"]"),
                valid.replace("\"sides\":[\"axis\"]", "\"sides\":[\"neutral\"]"),
                valid.replace("\"player\":\"local\"", "\"player\":\" \""),
            )

        for (text in broken) {
            assertTrue(text != valid, "the replacement must apply: $text")
            val reading = assertIs<SavedGameReading.Unreadable>(GameJson.readSavedGame(text), text)
            assertIs<GameDocumentIssue.MalformedDocument>(reading.issues.single(), text)
        }
    }

    @Test
    fun decodingAnUnreadableGameStillThrows() {
        assertFailsWith<IllegalArgumentException> { GameJson.decodeSavedGame("{}") }
    }
}

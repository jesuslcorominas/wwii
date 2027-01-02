package com.jesuslcorominas.mesademando.core.victory

import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.AA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.ALFA
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.BB
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.RR
import com.jesuslcorominas.mesademando.core.conquest.ConquestWorld.land
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.VictoryReason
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

/** The result of a game in the saved format (version 7) and through a replay. */
class VictoryJsonTest {
    private val context = ConquestWorld.context()
    private val engine = GameEngine(context)
    private val placed =
        mapOf(
            land(AA, 1) to HexCoord(1, 0),
            land(BB, 1) to HexCoord(4, 0),
            land(RR, 1) to HexCoord(6, 0),
        )
    private val playing = ConquestWorld.state(context, placed, Side.USSR)

    @Test
    fun everyResultRoundTrips() {
        val results =
            VictoryReason.entries.map { GameResult.Won(listOf(Side.WESTERN_ALLIES, Side.USSR), it, 3) } +
                DrawReason.entries.map { GameResult.Drawn(18, it) } +
                GameResult.Won(listOf(Side.AXIS), VictoryReason.SURRENDER, 1)

        for (result in results) {
            val state = playing.copy(position = playing.position.copy(turn = result.turn), result = result)
            val text = GameJson.encodeState(state)
            assertEquals(state, GameJson.decodeState(text), text)
        }
    }

    @Test
    fun theResultIsWrittenWithItsReasonAndTurn() {
        val text =
            GameJson.encodeState(
                playing.copy(result = GameResult.Won(listOf(Side.AXIS), VictoryReason.FORCE_RATIO, 2)),
            )

        assertTrue("\"formatVersion\":10" in text)
        assertTrue(
            "\"result\":{\"type\":\"won\",\"sides\":[\"axis\"],\"reason\":\"force_ratio\",\"turn\":2}" in text,
            text,
        )
        assertTrue("\"result\"" !in GameJson.encodeState(playing))
    }

    @Test
    fun aGameThatEndedReplaysToTheSameResult() {
        val surrendered = playing.copy(cityOwners = playing.cityOwners + (ALFA to BB))
        val game = SavedGame(surrendered, listOf(GameAction.EndPhase(Side.USSR)))

        val replayed =
            assertIs<ReplayResult.Completed>(engine.replay(GameJson.decodeSavedGame(GameJson.encodeSavedGame(game))))
        val direct = assertIs<ActionResult.Applied>(engine.apply(surrendered, GameAction.EndPhase(Side.USSR)))

        assertEquals(direct.state, replayed.state)
        assertEquals(
            GameResult.Won(listOf(Side.WESTERN_ALLIES, Side.USSR), VictoryReason.SURRENDER, 1),
            replayed.state.result,
        )

        // An action saved after the end makes the replay fail on it.
        val tooLong = SavedGame(surrendered, game.actions + GameAction.EndPhase(Side.USSR))
        assertEquals(1, assertIs<ReplayResult.Failed>(engine.replay(tooLong)).index)
    }

    @Test
    fun malformedResultsAreRejected() {
        val valid =
            GameJson.encodeState(
                playing.copy(
                    position = playing.position.copy(turn = 2),
                    result = GameResult.Won(listOf(Side.AXIS), VictoryReason.SURRENDER, 2),
                ),
            )
        GameJson.decodeState(valid)
        val broken =
            listOf(
                valid.replace("\"turn\":2}", "\"turn\":0}"),
                // A result of another turn than the position it was saved at.
                valid.replace("\"turn\":2}", "\"turn\":3}"),
                valid.replace("[\"axis\"]", "[]"),
                valid.replace("[\"axis\"]", "[\"neutral\"]"),
                valid.replace("[\"axis\"]", "[\"axis\",\"axis\"]"),
                valid.replace("\"surrender\"", "\"resignation\""),
                valid.replace("\"type\":\"won\"", "\"type\":\"lost\""),
            )

        for (text in broken) {
            val error = assertFailsWith<InvalidGameDocumentException>(text) { GameJson.decodeState(text) }
            assertIs<GameDocumentIssue.MalformedDocument>(error.issues.single(), text)
        }
    }
}

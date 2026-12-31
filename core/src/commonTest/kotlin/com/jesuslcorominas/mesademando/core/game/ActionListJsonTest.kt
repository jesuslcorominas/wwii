package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.game.json.InvalidGameDocumentException
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ActionListJsonTest {
    private val counter = CounterId("AA-L01")
    private val carrier = CounterId("AA-A01")
    private val hex = HexCoord(1, -2)

    private val every =
        listOf(
            GameAction.PlaceCounter(Side.AXIS, counter, hex),
            GameAction.MoveCounter(Side.WESTERN_ALLIES, counter, listOf(hex, HexCoord(2, -2))),
            GameAction.Embark(Side.USSR, counter, carrier),
            GameAction.Embark(Side.AXIS, counter, carrier, listOf(hex)),
            GameAction.Disembark(Side.AXIS, counter, hex),
            GameAction.DeclareCombat(Side.AXIS, listOf(hex), listOf(counter, carrier)),
            GameAction.AdvanceAfterCombat(Side.AXIS, counter, hex),
            GameAction.EndPhase(Side.AXIS),
            GameAction.LoseTurn(Side.AXIS),
        )

    @Test
    fun everyActionRoundTrips() {
        assertEquals(every, GameJson.decodeActions(GameJson.encodeActions(every)))
    }

    @Test
    fun theTextIsTheOneInsideASavedGame() {
        val list = GameJson.encodeActions(every)
        val saved = GameJson.encodeSavedGame(SavedGame(TestGames.engine().start(1), every))

        assertEquals(
            """[{"type":"end_phase","side":"axis"}]""",
            GameJson.encodeActions(listOf(GameAction.EndPhase(Side.AXIS))),
        )
        assertEquals(saved.substringAfter("\"actions\":"), "$list}")
    }

    @Test
    fun anEmptyListIsRead() {
        assertEquals("[]", GameJson.encodeActions(emptyList()))
        assertEquals(emptyList(), GameJson.decodeActions("[]"))
    }

    @Test
    fun whatIsNotAListOfActionsIsRejected() {
        val wrong =
            listOf(
                "",
                "null",
                "7",
                "{}",
                "[",
                "[null]",
                "[7]",
                "[[]]",
                "[] []",
                """{"type":"end_phase","side":"axis"}""",
                """[{"type":"surrender","side":"axis"}]""",
                """[{"side":"axis"}]""",
                """[{"type":"end_phase"}]""",
                """[{"type":"end_phase","side":"martians"}]""",
                """[{"type":"end_phase","side":"axis","extra":1}]""",
                """[{"type":"place_counter","side":"axis","counter":" ","hex":{"q":0,"r":0}}]""",
                """[{"type":"place_counter","side":"axis","counter":"A","hex":{"q":0.5,"r":0}}]""",
                """[{"type":"place_counter","side":"axis","counter":"A","hex":{"q":99999999999,"r":0}}]""",
                """[{"type":"move_counter","side":"axis","counter":"A","path":[null]}]""",
            )

        for (text in wrong) assertFailsWith<InvalidGameDocumentException>(text) { GameJson.decodeActions(text) }
    }

    /** The rival writes this text: it must not be able to exhaust the stack of whoever reads it. */
    @Test
    fun deepNestingIsRejected() {
        val deep = 24_000

        for (open in listOf("[", "[{\"a\":", """[{"a":[""")) {
            assertFailsWith<InvalidGameDocumentException>(
                open,
            ) { GameJson.decodeActions(open.repeat(deep / open.length)) }
        }
        // Before the type, the reader has to go through the whole value without knowing what it is.
        val nested = "[".repeat(deep) + "]".repeat(deep)
        val hidden = """[{"path":$nested,"type":"move_counter","side":"axis","counter":"A"}]"""
        assertFailsWith<InvalidGameDocumentException> { GameJson.decodeActions(hidden) }
    }

    @Test
    fun bracketsInsideATextAreNotNesting() {
        val odd = listOf(GameAction.Disembark(Side.AXIS, CounterId("[[[[[[[[[[\"[[[[\\"), hex))

        assertEquals(odd, GameJson.decodeActions(GameJson.encodeActions(odd)))
    }
}

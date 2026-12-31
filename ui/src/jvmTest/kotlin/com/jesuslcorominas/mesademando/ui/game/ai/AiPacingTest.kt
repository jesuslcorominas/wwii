package com.jesuslcorominas.mesademando.ui.game.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.play.DiceRoll
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.OtherTurnPace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** After a combat of the AI, the next action waits for the whole roll on the panel, and then for the reading. */
class AiPacingTest {
    private val attacker = CounterId("a")
    private val combat = GameAction.DeclareCombat(Side.entries.first(), listOf(HexCoord(0, 0)), listOf(attacker))

    private fun resolved(rounds: Int) =
        listOf(
            CombatEvent.CombatResolved(
                BattleKind.entries.first(),
                listOf(attacker),
                listOf(CounterId("d")),
                List(rounds) { i -> if (i < rounds - 1) tie() else win() },
                CombatWinner.ATTACKER,
                emptyList(),
            ),
        )

    private fun tie() = CombatRound(listOf(4), listOf(4), listOf(4), listOf(4))

    private fun win() = CombatRound(listOf(5), listOf(3), listOf(5), listOf(3))

    @Test
    fun aCombatWaitsForEveryRoundOfItsRollAndThenForTheReading() {
        for (rounds in 1..3) {
            for (level in listOf(AnimationLevel.FULL, AnimationLevel.FAST)) {
                val halves = if (level == AnimationLevel.FULL) 1 else 2
                val reading = AiPacing.COMBAT_READ_MILLIS / halves
                assertEquals(
                    DiceRoll.totalMillis(level, rounds) + reading,
                    AiPacing.millis(combat, level, resolved(rounds)),
                    "$rounds rounds, $level",
                )
            }
        }
        // Two repeats of a tie take longer than a roll of one round.
        val one = AiPacing.millis(combat, AnimationLevel.FULL, resolved(1))
        val three = AiPacing.millis(combat, AnimationLevel.FULL, resolved(3))
        assertEquals(
            DiceRoll.totalMillis(AnimationLevel.FULL, 3) - DiceRoll.totalMillis(AnimationLevel.FULL, 1).toLong(),
            three - one,
        )
    }

    @Test
    fun withoutAnimationsNothingWaitsAndWithLessMotionTheDiceDoNot() {
        assertEquals(0L, AiPacing.millis(combat, AnimationLevel.NONE, resolved(3)))
        // The system asks for less motion: the dice do not roll, but the result is still read.
        assertEquals(
            AiPacing.COMBAT_READ_MILLIS,
            AiPacing.millis(combat, AnimationLevel.FULL, resolved(3), diceLevel = AnimationLevel.NONE),
        )
    }

    @Test
    fun aCombatWithNoEventsWaitsForOneRound() {
        assertEquals(
            DiceRoll.totalMillis(AnimationLevel.FULL, 1) + AiPacing.COMBAT_READ_MILLIS,
            AiPacing.millis(combat, AnimationLevel.FULL),
        )
    }

    @Test
    fun theSlowPaceDoublesTheTimeAndKeepsEveryMarkedActionAWhileAlsoWithNoAnimations() {
        val move = GameAction.MoveCounter(Side.entries.first(), attacker, listOf(HexCoord(0, 1), HexCoord(0, 2)))
        val close = GameAction.EndPhase(Side.entries.first())
        for (level in AnimationLevel.entries) {
            for (action in listOf(move, combat)) {
                val events = if (action == combat) resolved(1) else emptyList()
                val normal = AiPacing.millis(action, level, events)
                assertEquals(
                    maxOf(normal * 2, AiPacing.SLOW_READ_MILLIS),
                    AiPacing.millis(action, level, events, pace = OtherTurnPace.SLOW),
                    "$action at $level",
                )
                assertEquals(0L, AiPacing.millis(action, level, events, pace = OtherTurnPace.STEP))
                assertTrue(AiPacing.waitsForNext(action, OtherTurnPace.STEP))
                assertFalse(AiPacing.waitsForNext(action, OtherTurnPace.SLOW))
            }
            assertEquals(0L, AiPacing.millis(close, level, pace = OtherTurnPace.SLOW))
            assertFalse(AiPacing.waitsForNext(close, OtherTurnPace.STEP), "closing a phase does not stop")
        }
    }
}

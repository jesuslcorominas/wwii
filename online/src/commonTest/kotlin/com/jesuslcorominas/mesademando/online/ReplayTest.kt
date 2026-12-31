package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.Dice
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.Ruleset
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.online.TestWorld.ANA
import com.jesuslcorominas.mesademando.online.TestWorld.BEA
import com.jesuslcorominas.mesademando.online.TestWorld.CARLOS
import com.jesuslcorominas.mesademando.online.TestWorld.THREE
import com.jesuslcorominas.mesademando.online.TestWorld.TWO
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReplayTest {
    private val engine = TestWorld.engine

    private fun Script.replayed(all: List<Submission> = submissions): GameReplay =
        replay(game, all, engine, checkNotNull(initialState(game, engine)))

    private fun Script.issueOf(submission: Submission): SubmissionIssue {
        val illegal = assertIs<GameReplay.Illegal>(replayed(submissions + submission))
        assertEquals(submission.number, illegal.number)
        assertEquals(submission.author, illegal.author)
        assertEquals(state, illegal.state)
        return illegal.issue
    }

    @Test
    fun aGameOfTwoWithTwoSidesForOneIsRepeatedToTheEnd() {
        val script = Script(TestWorld.started(TWO))

        while (!script.state.isOver) script.playTurn()

        assertEquals(GameReplay.Legal(script.state), script.replayed())
        assertEquals(Next.Over, script.submissions.last().next)
        // Bravo's turn is followed by Charlie's, of the same player, and then by Charlie's second one.
        assertEquals(
            listOf(BEA, BEA, ANA, BEA, BEA, BEA, BEA, ANA),
            script.submissions.take(8).map { assertIs<Next.Turn>(it.next).player },
        )
    }

    @Test
    fun aGameOfThreeWithLostTurnsIsRepeatedToTheEnd() {
        val script = Script(TestWorld.started(THREE))

        while (!script.state.isOver) {
            if (script.submissions.size % 2 == 0) {
                script.playTurn()
            } else {
                script.loseTurn(script.game.seats.first { it != script.active })
            }
        }

        assertEquals(GameReplay.Legal(script.state), script.replayed())
        assertEquals(setOf(ANA, BEA, CARLOS), script.submissions.map { it.author }.toSet())
    }

    @Test
    fun theSeatThatStartsAndTheSeedComeFromTheGame() {
        val game = TestWorld.started(THREE)

        val start = checkNotNull(initialState(game, engine))

        assertEquals(BEA, game.playerOf(start.activeSide))
        assertEquals(-8878219965818958495L, start.seed)
    }

    @Test
    fun aGameThatDoesNotFitHasNoStart() {
        val game = TestWorld.started()

        assertNull(initialState(game.copy(seeds = game.seeds - BEA), engine))
        assertNull(initialState(game.copy(seeds = game.seeds + (BEA to "F".repeat(32))), engine))
        assertNull(initialState(game.copy(seats = listOf(ANA)), engine))
        assertNull(initialState(game.copy(setup = TWO.copy(dice = DiceModel.RIVAL_VALUES)), engine))
        assertNull(initialState(game.copy(setup = TWO.copy(firstSeat = 1)), engine))
    }

    @Test
    fun theSidesHaveToBeThoseOfTheScenario() {
        assertTrue(TWO.fits(engine))
        assertTrue(THREE.fits(engine))
        assertFalse(TWO.copy(sides = TWO.sides - Side.USSR).fits(engine))
        assertFalse(TWO.copy(sides = TWO.sides + (Side.NEUTRAL to 1)).fits(engine))
        assertFalse(TWO.copy(sides = TWO.sides.mapValues { 0 }).fits(engine))
        assertFalse(TWO.copy(players = 3).fits(engine))
    }

    @Test
    fun whatCannotBeReadIsIllegal() {
        val script = Script(TestWorld.started())
        val honest = script.write(script.restOfTurn().first())

        for (text in listOf("[]", "{}", "nonsense", """[{"type":"end_phase","side":"nobody"}]""")) {
            assertEquals(SubmissionIssue.UNREADABLE, script.issueOf(honest.copy(actions = text)), text)
        }
    }

    @Test
    fun everyActionIsOfTheActiveSide() {
        val script = Script(TestWorld.started())
        val both = listOf(GameAction.EndPhase(Side.AXIS), GameAction.EndPhase(Side.WESTERN_ALLIES))
        val honest = script.write(script.restOfTurn().first())

        assertEquals(SubmissionIssue.WRONG_SIDE, script.issueOf(honest.copy(actions = GameJson.encodeActions(both))))
    }

    @Test
    fun whoHasTheSidePlaysItAndAnotherClaimsIt() {
        val script = Script(TestWorld.started())
        val lose = GameAction.LoseTurn(Side.AXIS)

        assertEquals(
            SubmissionIssue.WRONG_AUTHOR,
            script.issueOf(script.write(script.restOfTurn().first(), author = BEA)),
        )
        assertEquals(
            SubmissionIssue.WRONG_AUTHOR,
            script.issueOf(script.write(lose, author = ANA, kind = SubmissionKind.LOST_TURN)),
        )
    }

    @Test
    fun aPlayHasNoLostTurnAndAClaimHasNothingElse() {
        val script = Script(TestWorld.started())
        val lose = GameAction.LoseTurn(Side.AXIS)
        val claim = script.write(lose, author = BEA, kind = SubmissionKind.LOST_TURN)
        val place = script.restOfTurn().first()

        assertEquals(SubmissionIssue.WRONG_KIND, script.issueOf(script.write(lose)))
        for (actions in listOf(listOf(script.endPhase()), listOf(place, lose), listOf(lose, lose))) {
            assertEquals(
                SubmissionIssue.WRONG_KIND,
                script.issueOf(claim.copy(actions = GameJson.encodeActions(actions))),
            )
        }
    }

    @Test
    fun whatTheEngineRejectsIsIllegal() {
        val script = Script(TestWorld.started())
        val honest = script.write(script.restOfTurn().first())
        val huge = Int.MAX_VALUE
        val own = CounterId("AA-L01")
        val hostile =
            listOf(
                // Things that do not exist.
                GameAction.PlaceCounter(Side.AXIS, CounterId("ZZ-L99"), HexCoord(0, 0)),
                GameAction.PlaceCounter(Side.AXIS, own, HexCoord(huge, huge)),
                GameAction.Embark(Side.AXIS, own, CounterId("nothing")),
                // Another phase, or somebody else's counter.
                GameAction.MoveCounter(Side.AXIS, own, listOf(HexCoord(1, 0))),
                GameAction.DeclareCombat(Side.AXIS, listOf(HexCoord(2, 0)), listOf(own)),
                GameAction.PlaceCounter(Side.AXIS, CounterId("BB-L01"), HexCoord(2, 0)),
                // Absurd amounts.
                GameAction.MoveCounter(Side.AXIS, own, List(2_000) { HexCoord(huge - it, -huge) }),
                GameAction.DeclareCombat(Side.AXIS, List(2_000) { HexCoord(it, 0) }, List(2_000) { own }),
                GameAction.DeclareCombat(Side.AXIS, emptyList(), emptyList()),
            )

        for (action in hostile) {
            val submission = honest.copy(actions = GameJson.encodeActions(listOf(action)))
            assertEquals(SubmissionIssue.REJECTED, script.issueOf(submission), action.toString().take(80))
        }
    }

    /** A ruleset with a fault: an action that should be rejected makes it fail. */
    private class Faulty(
        real: Ruleset,
        private val failure: Throwable,
    ) : Ruleset by real {
        override fun resolve(
            context: GameContext,
            state: GameState,
            action: GameAction,
            dice: Dice,
        ): ActionResult = throw failure
    }

    private fun replayWith(failure: Throwable): GameReplay {
        val real = engine.context
        val faulty = GameEngine(GameContext(real.fullMap, real.catalog, real.setup, Faulty(real.ruleset, failure)))
        val script = Script(TestWorld.started())
        script.play(script.restOfTurn().first())
        return replay(script.game, script.submissions, faulty, checkNotNull(initialState(script.game, faulty)))
    }

    @Test
    fun aSubmissionThatMakesTheEngineFailIsIllegal() {
        for (failure in listOf(IllegalStateException("fault"), NoSuchElementException(), IndexOutOfBoundsException())) {
            val illegal = assertIs<GameReplay.Illegal>(replayWith(failure))

            assertEquals(SubmissionIssue.REJECTED, illegal.issue)
            assertEquals(1, illegal.number)
        }
    }

    @Test
    fun aCancellationIsNotAnIllegalSubmission() {
        assertFailsWith<CancellationException> { replayWith(CancellationException("cancelled")) }
    }

    /** Turn 1 with Alfa next to Bravo, in the combat phase. */
    private fun atCombat(): Script {
        val script = Script(TestWorld.started())
        script.play(
            GameAction.PlaceCounter(Side.AXIS, CounterId("AA-L01"), HexCoord(1, 0)),
            GameAction.PlaceCounter(Side.AXIS, CounterId("AA-L02"), HexCoord(0, 0)),
            script.endPhase(),
        )
        script.play(
            GameAction.PlaceCounter(Side.WESTERN_ALLIES, CounterId("BB-L01"), HexCoord(2, 0)),
            GameAction.PlaceCounter(Side.WESTERN_ALLIES, CounterId("BB-L02"), HexCoord(3, 0)),
            script.endPhase(),
        )
        script.playTurn()
        script.play(script.endPhase(), script.endPhase())
        return script
    }

    @Test
    fun onlyTheLastActionThrowsDice() {
        val script = atCombat()
        val attack = GameAction.DeclareCombat(Side.AXIS, listOf(HexCoord(2, 0)), listOf(CounterId("AA-L01")))

        assertEquals(SubmissionIssue.EARLY_DICE, script.issueOf(script.write(attack, script.endPhase())))

        script.play(attack)
        assertEquals(GameReplay.Legal(script.state), script.replayed())
    }

    @Test
    fun whatComesNextHasToBeTrue() {
        val script = Script(TestWorld.started())
        val same = script.write(script.restOfTurn().first())
        val turn = script.write(*script.restOfTurn().toTypedArray())

        assertEquals(Next.Same, same.next)
        assertEquals(Next.Turn(BEA), turn.next)
        for (lie in listOf(Next.Turn(ANA), Next.Turn(BEA), Next.Over)) {
            assertEquals(SubmissionIssue.WRONG_NEXT, script.issueOf(same.copy(next = lie)))
        }
        for (lie in listOf(Next.Same, Next.Turn(ANA), Next.Over)) {
            assertEquals(SubmissionIssue.WRONG_NEXT, script.issueOf(turn.copy(next = lie)))
        }
    }

    @Test
    fun theFirstIllegalSubmissionIsTheOneReported() {
        val script = Script(TestWorld.started())
        repeat(4) { script.playTurn() }
        val all = script.submissions.map { if (it.number in 2..3) it.copy(next = Next.Over) else it }

        val illegal = assertIs<GameReplay.Illegal>(script.replayed(all))

        assertEquals(2, illegal.number)
        assertEquals(BEA, illegal.author)
    }

    /** Charlie closes turn 1 and opens turn 2, with no die in between. */
    @Test
    fun aSubmissionMayGoOnInTheNextTurnOfTheSameSide() {
        val script = Script(TestWorld.started())
        repeat(5) { script.playTurn() }
        assertEquals(1 to Side.USSR, script.state.turn to script.state.activeSide)
        val close = script.restOfTurn()
        val opening = GameAction.EndPhase(Side.USSR)

        val submission = script.play(*close.toTypedArray(), opening)

        assertEquals(Next.Turn(BEA), submission.next)
        assertEquals(2 to Side.USSR, script.state.turn to script.state.activeSide)
        assertEquals(GameReplay.Legal(script.state), script.replayed())
    }

    @Test
    fun repeatingFromAnIntermediateStateGivesTheSame() {
        val script = Script(TestWorld.started())
        repeat(3) { script.playTurn() }
        val half = script.state
        repeat(3) { script.playTurn() }

        assertEquals(script.replayed(), replay(script.game, script.submissions.drop(3), engine, half))
        assertNotEquals(half, script.state)
        assertTrue(
            script.state.counters.values
                .none { it is CounterLocation.PendingDeployment },
        )
    }
}

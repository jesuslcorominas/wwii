package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.online.TestWorld.ANA
import com.jesuslcorominas.mesademando.online.TestWorld.BEA
import com.jesuslcorominas.mesademando.online.TestWorld.TWO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The table of docs/online.md, section 7, row by row, and which row wins when several apply. */
class VerdictTest {
    private val engine = TestWorld.engine

    private fun judge(
        game: OnlineGame,
        submissions: List<Submission>,
        appCompat: Int = ONLINE_COMPAT,
    ): OnlineResult<Verdict> = verdict(game, submissions, appCompat) { engine }

    private fun verdictOf(
        game: OnlineGame,
        submissions: List<Submission>,
        appCompat: Int = ONLINE_COMPAT,
    ): Verdict = assertIs<OnlineResult.Success<Verdict>>(judge(game, submissions, appCompat)).value

    private fun script(turns: Int = 3) = Script(TestWorld.started()).apply { repeat(turns) { playTurn() } }

    private fun finished() = Script(TestWorld.started()).apply { while (!state.isOver) playTurn() }

    /** The submissions of [this] with number 2, of Bea, turned illegal. */
    private fun Script.withALie() = submissions.map { if (it.number == 2) it.copy(next = Next.Same) else it }

    private fun OnlineGame.voided() = copy(state = OnlineGameState.VOIDED, closedBy = ANA)

    private fun OnlineGame.leftBy(player: PlayerId) =
        copy(state = OnlineGameState.ABANDONED, left = player, closedBy = player)

    private fun OnlineGame.invalidatedBy(player: PlayerId) =
        copy(state = OnlineGameState.INVALID, closedBy = player, about = 1)

    @Test
    fun row1AVoidedGameHasNoWinner() {
        assertEquals(Verdict.Voided, verdictOf(script().played().voided(), script().submissions))
    }

    @Test
    fun row2AnotherCompatibilityCannotBeChecked() {
        val script = script()

        for (compat in listOf(ONLINE_COMPAT - 1, ONLINE_COMPAT + 1)) {
            assertEquals(Verdict.Unverifiable, verdictOf(script.played(), script.submissions, compat))
        }
    }

    @Test
    fun whatTheAppDoesNotKnowCannotBeCheckedEither() {
        val script = script()
        val game = script.played()

        val unknown = verdict(game, script.submissions) { null }
        assertEquals(OnlineResult.Success(Verdict.Unverifiable), unknown)
        for (setup in listOf(TWO.copy(dice = DiceModel.RIVAL_VALUES), TWO.copy(firstSeat = 1))) {
            assertEquals(Verdict.Unverifiable, verdictOf(game.copy(setup = setup), emptyList()))
        }
    }

    @Test
    fun row3AnIllegalSubmissionLeavesNoWinnerAndSaysWhose() {
        val script = script()

        val cause = assertIs<Verdict.Invalid>(verdictOf(script.played(), script.withALie())).cause

        assertEquals(2, cause.number)
        assertEquals(BEA, cause.author)
    }

    @Test
    fun row4TheResultIsTheOneOfTheEngine() {
        val script = finished()
        val game = script.played().copy(state = OnlineGameState.FINISHED, turn = null)

        val verdict = assertIs<Verdict.Finished>(verdictOf(game, script.submissions))

        assertEquals(script.state.result, verdict.result)
        assertEquals(script.state, verdict.state)
    }

    @Test
    fun row5WhoLeftLoses() {
        val script = script()

        assertEquals(Verdict.Abandoned(BEA), verdictOf(script.played().leftBy(BEA), script.submissions))
        val dismissed = script.played().leftBy(BEA).copy(closedBy = ANA)
        assertEquals(Verdict.Abandoned(BEA), verdictOf(dismissed, script.submissions))
    }

    @Test
    fun row6WhoClosesALegalGameLoses() {
        val script = script()

        assertEquals(Verdict.ClosedLegalGame(ANA), verdictOf(script.played().invalidatedBy(ANA), script.submissions))
    }

    @Test
    fun row7OtherwiseItIsInPlay() {
        val script = script()
        val waiting = TestWorld.started().copy(state = OnlineGameState.WAITING, seats = listOf(ANA), seeds = emptyMap())

        assertEquals(Verdict.InPlay(script.state), verdictOf(script.played(), script.submissions))
        assertEquals(Verdict.InPlay(null), verdictOf(waiting, emptyList()))
        assertEquals(Verdict.InPlay(null), verdictOf(waiting.copy(state = OnlineGameState.READY), emptyList()))
    }

    @Test
    fun theFirstRowThatAppliesWins() {
        val script = script()
        val game = script.played()
        val legal = script.submissions
        val illegal = script.withALie()
        val ended = finished()
        val over = ended.played()
        val endedIllegal = ended.withALie()

        // 1 before 2 and before 3.
        assertEquals(Verdict.Voided, verdictOf(game.voided(), legal, ONLINE_COMPAT + 1))
        assertEquals(Verdict.Voided, verdictOf(game.voided(), illegal))
        // 2 before 3, 4, 5 and 6.
        assertEquals(Verdict.Unverifiable, verdictOf(game, illegal, ONLINE_COMPAT + 1))
        assertEquals(Verdict.Unverifiable, verdictOf(over, ended.submissions, ONLINE_COMPAT + 1))
        assertEquals(Verdict.Unverifiable, verdictOf(game.leftBy(ANA), legal, ONLINE_COMPAT + 1))
        assertEquals(Verdict.Unverifiable, verdictOf(game.invalidatedBy(ANA), legal, ONLINE_COMPAT + 1))
        // 3 before 4, 5 and 6.
        assertIs<Verdict.Invalid>(verdictOf(over.copy(state = OnlineGameState.FINISHED), endedIllegal))
        assertIs<Verdict.Invalid>(verdictOf(game.leftBy(ANA), illegal))
        assertIs<Verdict.Invalid>(verdictOf(game.invalidatedBy(ANA), illegal))
        // 4 before 5 and 6.
        assertIs<Verdict.Finished>(verdictOf(over.leftBy(ANA), ended.submissions))
        assertIs<Verdict.Finished>(verdictOf(over.invalidatedBy(ANA), ended.submissions))
        // 5 before 6: marking an abandoned game does not change who left it.
        val marked = game.leftBy(BEA).invalidatedBy(ANA)
        assertEquals(Verdict.Abandoned(BEA), verdictOf(marked, legal))
    }

    /** Sending something illegal and waiting for the other one to give up never wins. */
    @Test
    fun anIllegalSubmissionDoesNotWinWhateverTheOtherDoes() {
        val script = script()
        val game = script.played()

        for (closed in listOf(game, game.leftBy(ANA), game.leftBy(ANA).copy(closedBy = BEA), game.invalidatedBy(ANA))) {
            val verdict = assertIs<Verdict.Invalid>(verdictOf(closed, script.withALie()))
            assertEquals(BEA, verdict.cause.author)
        }
    }

    /** What the mark points at decides nothing. */
    @Test
    fun blamingAnHonestSubmissionLosesTheGame() {
        val script = script()

        for (about in 1..script.submissions.size) {
            val game = script.played().invalidatedBy(BEA).copy(about = about)
            assertEquals(Verdict.ClosedLegalGame(BEA), verdictOf(game, script.submissions))
        }
    }

    @Test
    fun withASubmissionMissingThereIsNoVerdict() {
        val script = script()
        val noVerdict = OnlineResult.Failure(OnlineError.NoConnection)
        val all = script.submissions

        for (incomplete in listOf(emptyList(), all.drop(1), all.dropLast(1), all - all[1], all + all[1])) {
            assertEquals(noVerdict, judge(script.played(), incomplete))
            assertEquals(noVerdict, judge(script.played().leftBy(ANA), incomplete))
        }
        assertEquals(noVerdict, judge(script.played().copy(fromCache = true), all))
    }

    @Test
    fun rows1And2NeedNoSubmissions() {
        val game = script().played()

        assertEquals(Verdict.Voided, verdictOf(game.voided(), emptyList()))
        assertEquals(Verdict.Unverifiable, verdictOf(game, emptyList(), ONLINE_COMPAT + 1))
    }

    @Test
    fun theOrderTheyWereReadInAndTheOnesAfterTheLastDoNotMatter() {
        val script = script(turns = 4)
        val before = script(turns = 3)

        val verdict = verdictOf(script.played().copy(last = 3), script.submissions.reversed())

        assertEquals(Verdict.InPlay(before.state), verdict)
    }
}

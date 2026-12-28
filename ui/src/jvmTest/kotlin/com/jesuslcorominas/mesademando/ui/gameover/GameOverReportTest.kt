package com.jesuslcorominas.mesademando.ui.gameover

import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.ending_collapse_won_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_draw_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_goals_lost_headline
import com.jesuslcorominas.mesademando.ui.resources.ending_surrender_won_headline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the end of a game tells, whoever reads it and however it is shown. */
class GameOverReportTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session = NewGameModel.initial(library).start(seed = 11)
    private val hotseat =
        NewGameModel.initial(library).selectSeat(session.sides[1], Seat.Player(2)).start(seed = 11)
    private val yours = session.yourSides.toList()
    private val theirs = session.sides - session.yourSides

    private fun story(name: String) = mapOf("es" to EndingStory(name, name), "en" to EndingStory(name, name))

    private fun endings(vararg cases: Endings.Case) =
        Endings(session.context.setup.id, cases.toList(), draw = story("draw"))

    private fun case(winner: Side) = Endings.Case(winner, emptyList(), emptyList(), story("won"), story("lost"))

    private fun report(
        winners: List<Side>?,
        reason: VictoryReason = VictoryReason.HOLD_CITIES_AT_END,
        endings: Endings? = null,
        of: GameSession = session,
        turn: Int = 7,
    ): GameOverReport {
        val result =
            winners?.let { GameResult.Won(it, reason, turn) } ?: GameResult.Drawn(turn, DrawReason.CAMPAIGN_OVER)
        return GameOverReport.of(of, of.initialState.copy(result = result), endings = endings)
    }

    private fun generalHeadline(report: GameOverReport) = assertIs<Story.General>(report.story).headline

    @Test
    fun whoWinsAndWhoLosesReadDifferentNews() {
        val endings = endings(case(yours.first()), case(theirs.first()))

        val won = report(yours, endings = endings)
        assertEquals(Outcome.VICTORY to Story.Written(story("won")), won.outcome to won.story)
        val lost = report(theirs, endings = endings)
        assertEquals(Outcome.DEFEAT to Story.Written(story("lost")), lost.outcome to lost.story)
        assertFalse(won.namesWinners || lost.namesWinners)
    }

    @Test
    fun severalPeopleAtTheDeviceReadTheNewsOfTheWinnersWithTheirNames() {
        val report = report(theirs, endings = endings(case(theirs.first())), of = hotseat)

        assertEquals(Outcome.VICTORY to Story.Written(story("won")), report.outcome to report.story)
        assertTrue(report.namesWinners)
        assertEquals(theirs, report.winners)
    }

    @Test
    fun withoutNewsOfItsOwnTheEndHasTheGeneralOnes() {
        // No file, one without a case that fits, and one of another setup.
        assertEquals(Res.string.ending_surrender_won_headline, generalHeadline(report(yours, VictoryReason.SURRENDER)))
        assertEquals(
            Res.string.ending_collapse_won_headline,
            generalHeadline(report(yours, VictoryReason.FORCE_RATIO, endings(case(theirs.first())))),
        )
        assertEquals(
            Res.string.ending_goals_lost_headline,
            generalHeadline(report(theirs, endings = Endings("another", listOf(case(theirs.first())), draw = null))),
        )
    }

    @Test
    fun theDrawingIsThatOfTheNewsOrTheArmistice() {
        val drawn =
            Endings.Case(yours.first(), emptyList(), emptyList(), story("won"), story("lost"), Picture.ADVANCE_EAST)

        assertEquals(Picture.ADVANCE_EAST, report(yours, endings = endings(drawn)).picture)
        assertEquals(Picture.ARMISTICE, report(yours, endings = endings(case(yours.first()))).picture)
        assertEquals(Picture.ARMISTICE, report(theirs, endings = endings(drawn)).picture)
        assertEquals(Picture.ARMISTICE, report(null, endings = endings(drawn)).picture)
    }

    @Test
    fun aDrawHasItsNewsOrTheGeneralOnes() {
        val draw = report(null, endings = endings())
        assertEquals(Outcome.DRAW to Story.Written(story("draw")), draw.outcome to draw.story)
        assertNull(draw.rule)
        assertFalse(draw.namesWinners)
        assertEquals(Res.string.ending_draw_headline, generalHeadline(report(null)))
    }

    @Test
    fun theDateIsThatOfTheLastTurn() {
        val calendar = session.context.setup.calendar!!

        assertEquals(calendar.periodOf(7), report(yours).period)
        assertEquals(7, report(yours).turn)
        // Past the last turn, when the rules keep playing.
        val late = session.context.setup.lastTurn + 2
        assertEquals(calendar.periodOf(late), report(yours, turn = late).period)
    }

    @Test
    fun theTableGivesWhatEachSideHoldsAndTheGoalOfItsCoalition() {
        for (preset in library.setups.first().presets) {
            val of = NewGameModel.initial(library).selectPreset(preset.id).start(seed = 11)
            val report = report(yours, of = of)
            val shares = Victory.breakdown(of.context, of.initialState, of.sides)

            assertEquals(shares.map { it.side }, report.sides.map { it.side })
            assertEquals(shares.map { it.countersInPlay }, report.sides.map { it.counters })
            assertEquals(shares.map { it.objectiveCities }, report.sides.map { it.cities })
            for (side in report.sides) {
                val goal =
                    VictoryGoals.of(of.context).endGoals.first { goal ->
                        goal.coalitions?.any { side.side in it } ?: true
                    }
                assertEquals(goal.minimum, side.goal)
            }
            assertEquals(Victory.coalitions(of.context).filter { it.size > 1 }, report.sharedGoals)
        }
    }
}

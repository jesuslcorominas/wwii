package com.jesuslcorominas.mesademando.ui.tutorial

import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.play.MoveOptions
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.TargetKind
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The guide following real games of the tutorial. */
class TutorialRunTest {
    private val tutorial by lazy {
        TutorialDefinition.decode(TutorialFiles.real()).resolve(GameLibrary.of(TestData.documents()))
    }

    /** A game of the tutorial and its guide, which is told every change of the log as the screen does. */
    private inner class Game {
        private val session = tutorial.session()
        private val people = session.yourSides
        private val ai = HeuristicAi(AiProfiles.byIdOrDefault(session.aiProfileId))
        var log = PlayLog.of(session.context, session.initialState)
            private set
        var run = TutorialRun(people)

        val turn get() = log.state.turn
        val phase get() = log.state.phase
        val peoplePlay get() = log.state.activeSide in people

        private fun become(next: PlayLog) {
            run = run.after(log, next)
            log = next
        }

        fun apply(action: GameAction) = become(assertIs<PlayLog.Step.Applied>(log.apply(action)).log)

        /** The «next phase» button. */
        fun advance() = become(assertIs<PhaseAdvance.Outcome.Advanced>(PhaseAdvance.advance(log)).log)

        fun undo() = become(log.undo())

        fun goTo(step: Int) {
            while (run.current < step) run = run.next()
        }

        fun placeAll() = AutoDeployment.placeActive(log.context, log.state).forEach(::apply)

        /** The person's deployment and the AI's, up to the first turn of the person. */
        fun deploy() {
            placeAll()
            advance()
            aiTurn()
        }

        fun moveOne() {
            val counters =
                log.state.counters.keys
                    .sortedBy { it.value }
            val action =
                counters.firstNotNullOf { id ->
                    MoveOptions
                        .of(log.context, log.state, id)
                        ?.targets
                        ?.values
                        ?.firstOrNull { it.kind == TargetKind.MOVE && log.preview(it.action) is ActionResult.Applied }
                        ?.action
                }
            apply(action)
        }

        fun aiPhase() = ai.playPhase(log.context, log.state).actions

        /** The AI plays until it is the person's turn again. */
        fun aiTurn() {
            while (!log.state.isOver && !peoplePlay) aiPhase().forEach(::apply)
        }

        /** The rest of the person's turn and the AI's, without the person placing or moving anything. */
        fun passTurn() {
            val played = turn
            while (turn == played) {
                if (peoplePlay) advanceOrPlay() else aiTurn()
            }
            aiTurn()
        }

        /** Closes the phase, fighting first if it cannot be closed. */
        private fun advanceOrPlay() {
            if (PhaseAdvance.advance(log) is PhaseAdvance.Outcome.Refused) {
                aiPhase().filterNot { it is GameAction.EndPhase }.forEach(::apply)
            }
            advance()
        }
    }

    private fun atMovement() =
        Game().apply {
            deploy()
            advance()
            assertEquals(StandardRuleset.MOVEMENT, phase)
        }

    private fun atSecondTurnReinforcements() =
        Game().apply {
            deploy()
            passTurn()
            assertEquals(StandardRuleset.REINFORCEMENTS, phase)
            assertEquals(tutorial.setup.setup.firstTurn + 1, turn)
        }

    @Test
    fun closingTheDeploymentCompletesItsStep() {
        val game = Game()
        game.goTo(3)

        game.placeAll()
        assertEquals(3, game.run.current)
        game.advance()

        assertEquals(4, game.run.current)
    }

    @Test
    fun losingTheTurnClosesThePhaseItWasIn() {
        val game = Game()
        game.goTo(3)

        game.apply(GameAction.LoseTurn(game.log.state.activeSide))

        assertEquals(4, game.run.current)
    }

    @Test
    fun enteringTheDeploymentStepAfterDeployingSkipsIt() {
        val game = Game()
        game.deploy()
        assertEquals(1, game.run.current)

        game.run = game.run.next().next()

        assertEquals(4, game.run.current)
    }

    @Test
    fun movingACounterCompletesItsStep() {
        val game = atMovement()
        game.goTo(5)

        game.moveOne()

        assertEquals(6, game.run.current)
    }

    @Test
    fun declaringACombatCompletesItsStep() {
        val game = atMovement()
        game.goTo(5)
        game.aiPhase().forEach(game::apply)
        assertEquals(StandardRuleset.COMBAT, game.phase)
        assertEquals(6, game.run.current)
        val combat = game.aiPhase().first { it is GameAction.DeclareCombat }

        game.apply(combat)

        assertEquals(7, game.run.current)
    }

    @Test
    fun placingAReinforcementCompletesItsStep() {
        val game = atSecondTurnReinforcements()
        game.goTo(8)

        game.placeAll()

        assertEquals(9, game.run.current)
    }

    @Test
    fun theReinforcementStepWaitsForATurnThatBringsReinforcements() {
        val game = Game()
        game.deploy()
        game.goTo(8)
        assertEquals(StandardRuleset.REINFORCEMENTS, game.phase)

        game.passTurn()

        assertEquals(8, game.run.current)
        game.placeAll()
        assertEquals(9, game.run.current)
    }

    @Test
    fun whatTheAiDoesCompletesNothing() {
        val game = Game()
        game.placeAll()
        game.apply(GameAction.EndPhase(game.log.state.activeSide))
        game.run = TutorialRun(tutorial.session().yourSides, current = 3)
        while (!game.peoplePlay) game.aiPhase().forEach(game::apply)
        assertEquals(3, game.run.current)

        for (step in listOf(5, 6, 8)) {
            val other = Game()
            other.deploy()
            while (other.peoplePlay) other.advance()
            other.run = TutorialRun(tutorial.session().yourSides, current = step)
            val before = other.log.actions.size

            other.aiTurn()

            assertTrue(
                other.log.actions
                    .drop(before)
                    .any { it is GameAction.MoveCounter },
            )
            assertEquals(step, other.run.current)
        }
    }

    @Test
    fun closingTheMovementWithoutMovingLeavesItsStepBehind() {
        val game = atMovement()
        game.goTo(5)

        game.advance()

        assertEquals(6, game.run.current)
    }

    @Test
    fun aPhaseClosedInThisTurnSkipsItsStepButNotInTheNextOne() {
        val game = atMovement()
        game.advance()

        game.goTo(4)
        assertEquals(6, game.run.next().current)

        game.passTurn()
        game.goTo(5)
        assertEquals(5, game.run.current)
    }

    @Test
    fun closingReinforcementsWithoutPlacingThemLeavesItsStepBehind() {
        val game = atSecondTurnReinforcements()
        game.goTo(8)

        game.advance()

        assertEquals(9, game.run.current)
    }

    @Test
    fun reinforcementsAlreadyClosedInThisTurnSkipTheirStep() {
        val game = atSecondTurnReinforcements()
        game.goTo(7)
        game.advance()

        game.run = game.run.next()

        assertEquals(9, game.run.current)
    }

    @Test
    fun undoingTheMoveDoesNotGoBack() {
        val game = atMovement()
        game.goTo(5)
        game.moveOne()

        game.undo()

        assertEquals(6, game.run.current)
        assertEquals(6, game.run.furthest)
    }

    @Test
    fun nextGoesThroughEveryStepAndThenFinishes() {
        var run = TutorialRun(tutorial.session().yourSides)

        for (step in 2..TutorialScript.steps.size) {
            run = run.next()
            assertEquals(step, run.current)
            assertFalse(run.finished)
        }
        run = run.next()

        assertTrue(run.finished)
        assertEquals(TutorialScript.steps.size, run.current)
        assertEquals(run, run.next())
    }

    @Test
    fun aFinishedGuideIgnoresTheGame() {
        val game = Game()
        game.goTo(9)
        game.run = game.run.next()
        val finished = game.run

        game.deploy()

        assertEquals(finished, game.run)
    }

    @Test
    fun theSavedProgressNeverGoesBack() {
        val people = tutorial.session().yourSides
        val saved = AppSettings(tutorialFurthestStep = 7, tutorialCompleted = true)

        assertEquals(saved, saved.withTutorialProgress(TutorialRun(people)))
        assertEquals(7, TutorialRun(people, furthest = 7).next().furthest)
        assertEquals(
            AppSettings(tutorialFurthestStep = 9, tutorialCompleted = true),
            AppSettings().withTutorialProgress(TutorialRun(people, current = 9).next()),
        )
    }

    @Test
    fun aGuideLeftHalfWayResumesAtTheStepReached() {
        val people = tutorial.session().yourSides
        for (step in 2..TutorialScript.steps.size) {
            val run = TutorialRun.resume(people, furthest = step, completed = false)

            assertEquals(step, run.current, "resuming at step $step")
            assertEquals(step, run.furthest)
            assertFalse(run.finished)
        }
    }

    @Test
    fun aGuideNeverStartedOrCompletedStartsAtTheFirstStep() {
        val people = tutorial.session().yourSides

        assertEquals(1, TutorialRun.resume(people, furthest = 0, completed = false).current)
        val again = TutorialRun.resume(people, furthest = TutorialScript.steps.size, completed = true)
        assertEquals(1, again.current)
        assertEquals(TutorialScript.steps.size, again.furthest)
    }

    @Test
    fun aSavedStepOutOfRangeIsKeptWithinTheGuide() {
        val people = tutorial.session().yourSides

        assertEquals(1, TutorialRun.resume(people, furthest = -3, completed = false).current)
        val past = TutorialRun.resume(people, furthest = TutorialScript.steps.size + 5, completed = false)
        assertEquals(TutorialScript.steps.size, past.current)
    }

    @Test
    fun startingAgainGoesBackToTheFirstStep() {
        val people = tutorial.session().yourSides
        val halfWay = AppSettings(tutorialFurthestStep = 6)

        val saved = halfWay.withTutorialRestarted().withTutorialProgress(TutorialRun(people))
        val run = TutorialRun.resume(people, saved.tutorialFurthestStep, saved.tutorialCompleted)

        assertEquals(1, saved.tutorialFurthestStep)
        assertFalse(saved.tutorialCompleted)
        assertEquals(1, run.current)
        assertEquals(1, run.furthest)
    }
}

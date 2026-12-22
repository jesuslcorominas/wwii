package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.SampleCampaign
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The undo window of [PlayLog] in the phases that take placements: undo, withdraw and loading a game. */
class PlacementLogTest {
    private val context = RealGames.context(RealGames.CLASSIC)
    private val start: GameState = GameEngine(context).start(SampleCampaign.SEED)

    /** The first [count] placements [AutoDeployment] would play for the first side. */
    private fun placed(count: Int): PlayLog {
        var log = PlayLog.of(context, start)
        for (place in AutoDeployment.placeActive(context, start).take(count)) {
            log = (log.apply(place) as PlayLog.Step.Applied).log
        }
        return log
    }

    @Test
    fun withdrawingAPlacementGivesTheStateOfNeverPlacingIt() {
        val log = placed(4)
        val second = (log.actions[1] as GameAction.PlaceCounter).counter

        val withdrawn = log.withdraw(second)

        val kept = log.actions.filterIndexed { i, _ -> i != 1 }
        assertEquals(kept, withdrawn.actions)
        assertEquals(assertIs<ReplayResult.Completed>(GameEngine(context).replay(start, kept)).state, withdrawn.state)
        assertIs<CounterLocation.PendingDeployment>(withdrawn.state.locationOf(second))
        assertEquals(kept, withdrawn.saved.actions, "the saved game never holds a withdrawn placement")
        assertEquals(3, withdrawn.events.size)
        assertEquals(kept.map { (it as GameAction.PlaceCounter).counter }, withdrawn.placedThisPhase)
    }

    @Test
    fun withdrawingACounterNotPlacedInThePhaseChangesNothing() {
        val log = placed(2)
        val other = AutoDeployment.placeActive(context, start)[5].counter

        assertSame(log, log.withdraw(other))
    }

    @Test
    fun undoTakesOutTheLastPlacement() {
        val log = placed(3)

        val undone = log.undo()

        assertTrue(log.canUndo)
        assertEquals(log.actions.dropLast(1), undone.actions)
        assertEquals(placed(2).state, undone.state)
    }

    @Test
    fun closingThePhaseClosesTheWindow() {
        var log = PlayLog.of(context, start)
        for (place in AutoDeployment.placeActive(context, start)) log = (log.apply(place) as PlayLog.Step.Applied).log
        val first = (log.actions.first() as GameAction.PlaceCounter).counter

        val closed = (log.apply(GameAction.EndPhase(start.activeSide)) as PlayLog.Step.Applied).log

        assertFalse(closed.canUndo)
        assertEquals(emptyList(), closed.placedThisPhase)
        assertSame(closed, closed.withdraw(first))
    }

    @Test
    fun aGameLoadedInTheMiddleOfThePlacementsCanStillWithdrawThem() {
        val log = placed(3)
        val first = (log.actions.first() as GameAction.PlaceCounter).counter
        val saved = GameJson.decodeSavedGame(GameJson.encodeSavedGame(log.saved))

        val loaded = PlayLog.of(context, saved.initial, saved.actions)

        assertEquals(log.placedThisPhase, loaded.placedThisPhase)
        assertTrue(loaded.canUndo)
        assertEquals(log.withdraw(first).state, loaded.withdraw(first).state)
    }

    @Test
    fun aWithdrawnPlacementDoesNotComeBackWhenTheGameIsLoaded() {
        val log = placed(3)
        val second = (log.actions[1] as GameAction.PlaceCounter).counter
        val withdrawn = log.withdraw(second)
        val saved = GameJson.decodeSavedGame(GameJson.encodeSavedGame(withdrawn.saved))

        val loaded = PlayLog.of(context, saved.initial, saved.actions)

        assertIs<CounterLocation.PendingDeployment>(loaded.state.locationOf(second))
        assertFalse(second in loaded.placedThisPhase)
        assertEquals(withdrawn.state, loaded.state)
    }

    @Test
    fun aGameLoadedInTheReinforcementsOpensTheWindowFromTheStartOfThePhase() {
        val deployed = AutoDeployment.actions(context, start)
        val log = PlayLog.of(context, start, deployed)

        assertTrue(PlacementPhase.of(context, log.state) == PlacementPhase.REINFORCEMENTS)
        assertFalse(log.canUndo, "nothing placed yet in the reinforcements")
        assertEquals(emptyList(), log.placedThisPhase)
    }

    @Test
    fun aGameSavedInTheMiddleOfTheReinforcementsLoadsWithTheSameTray() {
        var log = PlayLog.of(context, start, AutoDeployment.actions(context, start))
        while (!(
                PlacementPhase.of(context, log.state) == PlacementPhase.REINFORCEMENTS &&
                    context.ruleset.placements(context, log.state).size > 1
            )
        ) {
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        val (counter, hexes) =
            context.ruleset
                .placements(context, log.state)
                .entries
                .first()
        log =
            (
                log.apply(
                    GameAction.PlaceCounter(log.state.activeSide, counter, hexes.first()),
                ) as PlayLog.Step.Applied
            ).log
        val saved = GameJson.decodeSavedGame(GameJson.encodeSavedGame(log.saved))

        val loaded = PlayLog.of(context, saved.initial, saved.actions)

        assertEquals(
            PlacementView.of(log, PlacementSelection.NONE),
            PlacementView.of(loaded, PlacementSelection.NONE),
        )
        assertEquals(listOf(counter), loaded.placedThisPhase)
        assertEquals(log.withdraw(counter).state, loaded.withdraw(counter).state)
    }

    @Test
    fun aGameLoadedInTheMovementStillCannotUndo() {
        val (movementContext, atMovement) = RealGames.atMovement(RealGames.CLASSIC)

        val loaded = PlayLog.of(movementContext, atMovement)

        assertFalse(loaded.canUndo)
    }
}

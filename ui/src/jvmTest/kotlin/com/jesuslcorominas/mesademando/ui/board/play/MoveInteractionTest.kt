package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.movement.MovementRejection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoveInteractionTest {
    private val game = RealGames.atMovement(RealGames.CLASSIC)
    private val context = game.first
    private val start = game.second
    private val log = PlayLog.of(context, start)
    private val interaction = MoveInteraction(humanSides = setOf(start.activeSide))

    private fun hexOf(
        state: GameState,
        id: CounterId,
    ) = (state.locationOf(id) as CounterLocation.OnMap).hex

    private fun own(state: GameState = start) =
        state.counters.entries
            .filter { (id, location) ->
                location is CounterLocation.OnMap &&
                    state.sideOfOrNull(context.counter(id)!!.nation) == state.activeSide
            }.map { it.key }
            .sortedBy { it.value }

    /** A counter with a move target that brings no nation into the war, and that target. */
    private fun quietMove(): Pair<CounterId, MoveTarget> {
        for (id in own()) {
            val options = MoveOptions.of(context, start, id) ?: continue
            val target =
                options.targets.values.firstOrNull {
                    it.kind == TargetKind.MOVE &&
                        interaction.tap(log, select(id), it.hex, true).let { out ->
                            (out.selection as? Selection.Preview)?.newWars?.isEmpty() == true
                        }
                } ?: continue
            return id to target
        }
        error("no quiet move")
    }

    private fun select(id: CounterId): Selection =
        interaction.tap(log, Selection.None, hexOf(start, id), closeEnough = true).selection

    private fun tap(
        selection: Selection,
        hex: HexCoord,
        closeEnough: Boolean = true,
        on: PlayLog = log,
    ) = interaction.tap(on, selection, hex, closeEnough)

    @Test
    fun tappingAnOwnCounterSelectsItWithItsOptions() {
        val (id, _) = quietMove()

        val picked = assertIs<Selection.Picked>(select(id))

        assertEquals(id, picked.counter)
        assertEquals(MoveOptions.of(context, start, id)!!.targets.keys, picked.options.targets.keys)
    }

    @Test
    fun aSecondTapOnTheSameTargetConfirmsAndAnotherTargetChangesThePreview() {
        val (id, target) = quietMove()
        val picked = select(id)
        val other =
            assertNotNull(
                picked.let {
                    (it as Selection.Picked).options.targets.keys.firstOrNull {
                        it !=
                            target.hex
                    }
                },
            )

        val preview = assertIs<Selection.Preview>(tap(picked, target.hex).selection)
        assertEquals(target.route, preview.target.route)

        val changed = assertIs<Selection.Preview>(tap(preview, other).selection)
        assertEquals(other, changed.target.hex)

        val back = assertIs<Selection.Preview>(tap(changed, target.hex).selection)
        val confirmed = tap(back, target.hex)
        assertEquals(Selection.None, confirmed.selection)
        assertEquals(Effect.Apply(target.action), confirmed.effect)
        assertEquals(confirmed, interaction.confirm(back), "the Move button does the same")
    }

    /** An empty hex that is not a target of [picked]. */
    private fun unreachableFor(picked: Selection): HexCoord =
        context.map.hexes.map { it.coord }.first {
            it !in (picked as Selection.Picked).options.targets &&
                start.countersAt(it).isEmpty()
        }

    @Test
    fun tappingTheSelectedCounterDeselects() {
        val (id, _) = quietMove()

        assertEquals(Selection.None, tap(select(id), hexOf(start, id)).selection)
    }

    @Test
    fun aHexOutOfReachKeepsTheCounterWithTheEnginesReason() {
        val (id, target) = quietMove()
        val picked = select(id)
        val unreachable = unreachableFor(picked)

        val refused = assertIs<Selection.Picked>(tap(picked, unreachable).selection)
        val fromPreview = assertIs<Selection.Picked>(tap(tap(picked, target.hex).selection, unreachable).selection)

        val reason = assertNotNull(Movement.explain(context, start, id, unreachable))
        assertEquals(MoveRefusal(unreachable, reason), refused.refusal)
        assertEquals(id, refused.counter)
        assertEquals(MoveRefusal(unreachable, reason), fromPreview.refusal)
    }

    @Test
    fun aSecondTapOnTheRefusedHexDeselectsAndATargetClearsTheReason() {
        val (id, target) = quietMove()
        val picked = select(id)
        val unreachable = unreachableFor(picked)
        val refused = tap(picked, unreachable).selection

        assertEquals(Selection.None, tap(refused, unreachable).selection)
        val preview = assertIs<Selection.Preview>(tap(refused, target.hex).selection)
        assertNull(preview.picked.refusal)
    }

    @Test
    fun aMovedCounterIsSelectedOnlyToSaySoAndAnotherSidesCounterIsNot() {
        val (id, target) = quietMove()
        val moved = assertIs<PlayLog.Step.Applied>(log.apply(target.action)).log

        val again = assertIs<Selection.Picked>(tap(Selection.None, target.hex, on = moved).selection)
        assertEquals(MovementRejection.AlreadyMoved(id), again.refusal?.reason)
        assertTrue(again.options.isEmpty)

        val enemy =
            start.counters.entries.first { (cid, location) ->
                location is CounterLocation.OnMap &&
                    start.sideOfOrNull(context.counter(cid)!!.nation) != start.activeSide
            }
        assertEquals(Selection.None, tap(Selection.None, (enemy.value as CounterLocation.OnMap).hex).selection)
    }

    @Test
    fun nothingIsSelectedOutsideTheMovementPhaseOfAHumanSide() {
        val (id, _) = quietMove()
        val notHuman = MoveInteraction(humanSides = emptySet())
        assertEquals(Selection.None, notHuman.tap(log, Selection.None, hexOf(start, id), true).selection)

        val closed = assertIs<PlayLog.Step.Applied>(log.apply(GameAction.EndPhase(start.activeSide))).log
        assertEquals(Selection.None, tap(Selection.None, hexOf(start, id), on = closed).selection)
    }

    @Test
    fun belowThePlayZoomATapOnlyZoomsIn() {
        val (id, target) = quietMove()

        val far = tap(Selection.None, hexOf(start, id), closeEnough = false)
        assertEquals(Selection.None, far.selection)
        assertEquals(Effect.ZoomTo(hexOf(start, id)), far.effect)

        val picked = select(id)
        val farTarget = tap(picked, target.hex, closeEnough = false)
        assertEquals(picked, farTarget.selection, "no preview below the play zoom")
        assertEquals(Effect.ZoomTo(target.hex), farTarget.effect)
    }

    @Test
    fun aMoveThatBringsANationIntoTheWarAsksFirstAndCancellingPlaysNothing() {
        val preview =
            assertNotNull(
                own().firstNotNullOfOrNull { id ->
                    val picked = select(id) as? Selection.Picked ?: return@firstNotNullOfOrNull null
                    picked.options.targets.keys.firstNotNullOfOrNull { hex ->
                        (tap(picked, hex).selection as? Selection.Preview)?.takeIf { it.newWars.isNotEmpty() }
                    }
                },
                "some move of turn 1 can only be made invading",
            )
        val target = preview.target
        assertTrue(preview.newWars.none { start.isAtWar(it) })

        val asking = tap(preview, target.hex)
        val dialog = assertIs<Selection.ConfirmWar>(asking.selection)
        assertEquals(Effect.Nothing, asking.effect)

        assertEquals(preview, interaction.cancel(dialog).selection)
        assertEquals(Outcome(Selection.None, Effect.Apply(target.action)), interaction.confirm(dialog))
    }

    @Test
    fun aStackSelectsItsCarrierAndTheListPicksTheCargoToLand() {
        val (cargo, embark) =
            own().firstNotNullOf { id ->
                MoveOptions
                    .of(context, start, id)
                    ?.targets
                    ?.values
                    ?.firstOrNull { it.kind == TargetKind.EMBARK }
                    ?.let { id to it }
            }
        val preview = assertIs<Selection.Preview>(tap(select(cargo), embark.hex).selection)
        assertEquals(TargetKind.EMBARK, preview.target.kind)
        val boarded = assertIs<PlayLog.Step.Applied>(log.apply(embark.action)).log
        val carrier = (boarded.state.locationOf(cargo) as CounterLocation.Aboard).carrier

        val stack = interaction.tap(boarded, Selection.None, embark.hex, true).selection
        val picked = assertIs<Selection.Picked>(stack)
        assertEquals(carrier, picked.counter)
        assertEquals(listOf(cargo), picked.cargo)

        val landing = assertIs<Selection.Picked>(interaction.pickCargo(boarded, picked, cargo).selection)
        assertEquals(cargo, landing.counter)
        assertTrue(
            landing.options.targets.values
                .all { it.kind == TargetKind.DISEMBARK },
        )
        landing.options.targets.values.firstOrNull()?.let { coast ->
            val shown = assertIs<Selection.Preview>(interaction.tap(boarded, landing, coast.hex, true).selection)
            assertEquals(listOf(embark.hex, coast.hex), shown.target.route)
        }
    }
}

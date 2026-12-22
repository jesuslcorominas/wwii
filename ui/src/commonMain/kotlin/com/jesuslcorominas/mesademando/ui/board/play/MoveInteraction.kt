package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.movement.MovementRejection
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/** What the player has chosen on the board during the movement phase. */
sealed interface Selection {
    data object None : Selection

    /**
     * [counter] is selected with what it can do ([options]). When it belongs to a stack (a carrier and its
     * cargo), [carrier] is the carrier and [cargo] what it carries, so the panel can list them. [refusal] is
     * why the last hex tapped is not one of its targets, as the engine tells it.
     */
    data class Picked(
        val counter: CounterId,
        val options: MoveOptions,
        val carrier: CounterId? = null,
        val cargo: List<CounterId> = emptyList(),
        val refusal: MoveRefusal? = null,
    ) : Selection

    /**
     * [target] of [picked] is shown before it is played: its route and the engine's [result] of playing it
     * now, and the nations it would bring into the war ([newWars]).
     */
    data class Preview(
        val picked: Picked,
        val target: MoveTarget,
        val result: ActionResult.Applied,
        val newWars: List<NationId>,
    ) : Selection

    /**
     * [preview] brings nations into the war: the player has to confirm it in a dialog. Cancelling goes back
     * to [back]: the preview itself, or the route being edited.
     */
    data class ConfirmWar(
        val preview: Preview,
        val back: Selection = preview,
    ) : Selection

    /**
     * The route of [original] is being edited stop by stop ([edit]). [preview] is the edited move as the
     * engine plays it now; [refusal] is why the last stop tapped was not added.
     */
    data class EditRoute(
        val original: Preview,
        val edit: RouteEdit,
        val preview: Preview,
        val refusal: RouteRefusal? = null,
    ) : Selection
}

/** The selected counter of this selection, or null if there is none. */
fun Selection.pickedOrNull(): Selection.Picked? =
    when (this) {
        is Selection.Picked -> this
        is Selection.Preview -> picked
        is Selection.ConfirmWar -> preview.picked
        is Selection.EditRoute -> preview.picked
        Selection.None -> null
    }

/** The move shown before it is played, or null if no target is previewed. */
fun Selection.previewOrNull(): Selection.Preview? =
    when (this) {
        is Selection.Preview -> this
        is Selection.ConfirmWar -> preview
        is Selection.EditRoute -> preview
        else -> null
    }

/** The selected counter cannot end its move in [hex], for [reason] ([Movement.explain]). */
data class MoveRefusal(
    val hex: HexCoord,
    val reason: MovementRejection,
)

/** What the screen has to do after an interaction, besides showing the new selection. */
sealed interface Effect {
    data object Nothing : Effect

    /** Apply [action] to the game (through [PlayLog.apply]) and clear the selection. */
    data class Apply(
        val action: GameAction,
    ) : Effect

    /** Zoom the camera in to the play level, centred on [hex]. */
    data class ZoomTo(
        val hex: HexCoord,
    ) : Effect
}

/** A new selection and what to do with it. */
data class Outcome(
    val selection: Selection,
    val effect: Effect = Effect.Nothing,
)

/**
 * The rules of the board's taps in the movement phase, as a pure function of the game and the current
 * selection; the screen keeps the selection and carries out the effects. It decides no game rule: what a
 * counter can do comes from [MoveOptions] and what an action does, from the engine ([PlayLog.preview]).
 *
 * Only the sides in [humanSides] are played here, and only in the phase whose actions include
 * [GameAction.MoveCounter] (as the ruleset says, never by its id).
 */
class MoveInteraction(
    private val humanSides: Set<Side>,
) {
    /** Whether the active side of [log] moves its counters on this screen now. */
    fun canPlay(log: PlayLog): Boolean {
        val state = log.state
        return !state.isOver &&
            state.activeSide in humanSides &&
            GameAction.MoveCounter::class in log.context.ruleset.actionsIn(state.phase)
    }

    /**
     * A tap on [hex]. Below the play zoom ([closeEnough] false) nothing is selected or moved: a tap on a
     * counter of the playing side, or on a target, only asks to zoom in on it. With a counter on the board
     * selected, a hex that is not one of its targets keeps it selected with the engine's reason
     * ([Selection.Picked.refusal]); a second tap there drops the selection. A counter of the playing side
     * that already moved is selected only to say so.
     */
    fun tap(
        log: PlayLog,
        selection: Selection,
        hex: HexCoord,
        closeEnough: Boolean,
    ): Outcome {
        val state = log.state
        if (!canPlay(log)) return Outcome(Selection.None)
        val picked = selection.picked()
        if (selection is Selection.EditRoute) return tapWhileEditing(log, selection, hex, closeEnough)
        if (!closeEnough) {
            val worthZooming = picked?.options?.get(hex) != null || ownCounterAt(log, hex) != null
            return Outcome(selection, if (worthZooming) Effect.ZoomTo(hex) else Effect.Nothing)
        }
        if (selection is Selection.Preview && selection.target.hex == hex) return confirm(selection)
        if (selection is Selection.ConfirmWar) return Outcome(selection)
        picked?.options?.get(hex)?.let { return preview(log, picked, it) }
        val counter = ownCounterAt(log, hex)
        if (picked != null && hexOf(state, picked.counter) == hex) return Outcome(Selection.None)
        if (counter == null) return Outcome(picked?.let { refuse(log, it, hex) } ?: Selection.None)
        return Outcome(pick(log, counter) ?: alreadyMoved(log, counter) ?: Selection.None)
    }

    /**
     * [picked] kept with why it cannot end in [hex], or null (no selection) when that reason is already shown,
     * when the counter is aboard a carrier (its targets are its landing hexes) or when the engine finds none.
     */
    private fun refuse(
        log: PlayLog,
        picked: Selection.Picked,
        hex: HexCoord,
    ): Selection.Picked? {
        if (picked.refusal?.hex == hex) return null
        if (hexOf(log.state, picked.counter) == null) return null
        val reason = Movement.explain(log.context, log.state, picked.counter, hex) ?: return null
        return picked.copy(refusal = MoveRefusal(hex, reason))
    }

    /** [counter] selected only to tell that it already moved this turn, or null if that is not why it cannot move. */
    private fun alreadyMoved(
        log: PlayLog,
        counter: CounterId,
    ): Selection.Picked? {
        val state = log.state
        if (!state.movement.hasMoved(counter)) return null
        val hex = hexOf(state, counter) ?: return null
        val options = MoveOptions.of(log.context, state, counter) ?: return null
        return Selection.Picked(counter, options, refusal = MoveRefusal(hex, MovementRejection.AlreadyMoved(counter)))
    }

    /** The player chose [cargo] in the list of the selected stack: it is selected to get off. */
    fun pickCargo(
        log: PlayLog,
        selection: Selection,
        cargo: CounterId,
    ): Outcome {
        val picked = selection.picked() ?: return Outcome(selection)
        if (!canPlay(log) || cargo !in picked.cargo) return Outcome(selection)
        val options = MoveOptions.of(log.context, log.state, cargo) ?: return Outcome(selection)
        return Outcome(picked.copy(counter = cargo, options = options, refusal = null))
    }

    /** The player chose the carrier in the list of the selected stack: it is selected to move with its cargo. */
    fun pickCarrier(
        log: PlayLog,
        selection: Selection,
    ): Outcome {
        val picked = selection.picked() ?: return Outcome(selection)
        val carrier = picked.carrier ?: return Outcome(selection)
        if (!canPlay(log)) return Outcome(selection)
        val options = MoveOptions.of(log.context, log.state, carrier) ?: return Outcome(selection)
        return Outcome(picked.copy(counter = carrier, options = options, refusal = null))
    }

    /**
     * The «Move» button: plays the previewed target (or the edited route), after the dialog if it brings
     * nations into the war.
     */
    fun confirm(selection: Selection): Outcome =
        when (selection) {
            is Selection.Preview -> play(selection, back = selection)
            is Selection.EditRoute -> play(selection.preview, back = selection)
            is Selection.ConfirmWar -> Outcome(Selection.None, Effect.Apply(selection.preview.target.action))
            else -> Outcome(selection)
        }

    private fun play(
        preview: Selection.Preview,
        back: Selection,
    ): Outcome =
        if (preview.newWars.isEmpty()) {
            Outcome(Selection.None, Effect.Apply(preview.target.action))
        } else {
            Outcome(Selection.ConfirmWar(preview, back))
        }

    /**
     * Back one step: the dialog to what it came from, the route edit to its preview, the preview to the
     * selected counter, that to nothing.
     */
    fun cancel(selection: Selection): Outcome =
        Outcome(
            when (selection) {
                is Selection.ConfirmWar -> selection.back
                is Selection.EditRoute -> selection.original
                is Selection.Preview -> selection.picked
                else -> Selection.None
            },
        )

    /** Whether the route of [selection] can be edited stop by stop: the preview of a move. */
    fun canEditRoute(selection: Selection): Boolean =
        selection is Selection.Preview && selection.target.kind == TargetKind.MOVE

    /**
     * The «Change route» button: the previewed move is edited stop by stop, starting with its own route and
     * no stop. Anything else, or a move the engine no longer accepts, stays as it is.
     */
    fun editRoute(
        log: PlayLog,
        selection: Selection,
    ): Outcome {
        if (!canPlay(log) || !canEditRoute(selection)) return Outcome(selection)
        selection as Selection.Preview
        return when (val built = RouteEdit.start(log, selection.picked.counter, selection.target)) {
            is RouteEdit.Built.Ok -> Outcome(editing(selection, built, previous = null))
            is RouteEdit.Built.Refused -> Outcome(selection)
        }
    }

    /** The «Remove stop» button: the edited route without its last stop. */
    fun removeStop(
        log: PlayLog,
        selection: Selection,
    ): Outcome {
        if (selection !is Selection.EditRoute || !canPlay(log)) return Outcome(selection)
        return when (val built = selection.edit.withoutLastStop(log)) {
            is RouteEdit.Built.Ok -> Outcome(editing(selection.original, built, previous = selection))
            is RouteEdit.Built.Refused -> Outcome(selection.copy(refusal = built.refusal))
        }
    }

    /**
     * A tap while editing a route: the destination plays it, a hex that can be the next stop adds it (or
     * keeps the route with why not) and any other hex changes nothing. Below the play zoom it only zooms in
     * on those hexes.
     */
    private fun tapWhileEditing(
        log: PlayLog,
        selection: Selection.EditRoute,
        hex: HexCoord,
        closeEnough: Boolean,
    ): Outcome {
        val edit = selection.edit
        val relevant = hex == edit.destination || hex in edit.waypoints
        if (!closeEnough) return Outcome(selection, if (relevant) Effect.ZoomTo(hex) else Effect.Nothing)
        if (hex == edit.destination) return confirm(selection)
        if (hex !in edit.waypoints) return Outcome(selection)
        return when (val built = edit.withStop(log, hex)) {
            is RouteEdit.Built.Ok -> Outcome(editing(selection.original, built, previous = selection))
            is RouteEdit.Built.Refused -> Outcome(selection.copy(refusal = built.refusal))
        }
    }

    /** The route edit of [original] after [built], keeping the preview of [previous] when nothing changed. */
    private fun editing(
        original: Selection.Preview,
        built: RouteEdit.Built.Ok,
        previous: Selection.EditRoute?,
    ): Selection.EditRoute {
        val result = built.result
        val preview =
            if (result == null) {
                previous?.preview ?: original
            } else {
                Selection.Preview(original.picked, built.edit.target, result, newWarsOf(result))
            }
        return Selection.EditRoute(original, built.edit, preview)
    }

    private fun preview(
        log: PlayLog,
        picked: Selection.Picked,
        target: MoveTarget,
    ): Outcome {
        val result = log.preview(target.action) as? ActionResult.Applied ?: return Outcome(picked)
        return Outcome(Selection.Preview(picked.copy(refusal = null), target, result, newWarsOf(result)))
    }

    /**
     * [counter] selected, or null if it can do nothing: no target of its own and, for a carrier, no cargo
     * that can get off.
     */
    private fun pick(
        log: PlayLog,
        counter: CounterId,
    ): Selection.Picked? {
        val state = log.state
        val options = MoveOptions.of(log.context, state, counter) ?: return null
        val cargo = state.countersAboard(counter)
        // The same as MoveOptions.canAct, with the options already worked out.
        if (options.isEmpty && cargo.none { MoveOptions.of(log.context, state, it)?.isEmpty == false }) return null
        return if (cargo.isEmpty()) {
            Selection.Picked(counter, options)
        } else {
            Selection.Picked(counter, options, carrier = counter, cargo = cargo)
        }
    }

    /** The counter of the active side on [hex], if any (one counter per hex: the carrier of a stack). */
    private fun ownCounterAt(
        log: PlayLog,
        hex: HexCoord,
    ): CounterId? {
        val state = log.state
        return state.countersAt(hex).firstOrNull { id ->
            log.context
                .counter(id)
                ?.nation
                ?.let(state::sideOfOrNull) == state.activeSide
        }
    }

    private fun hexOf(
        state: GameState,
        counter: CounterId,
    ): HexCoord? = (state.locationOf(counter) as? CounterLocation.OnMap)?.hex

    private fun Selection.picked(): Selection.Picked? = pickedOrNull()
}

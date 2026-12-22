package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/**
 * What the player has chosen in the tray while placing counters: the [nation] whose counters the tray shows
 * (null: the first one) and the [type] of counter to place (null: none chosen).
 */
data class PlacementSelection(
    val nation: NationId? = null,
    val type: CounterType? = null,
) {
    val picking: Boolean get() = type != null

    companion object {
        val NONE = PlacementSelection()
    }
}

/** What the screen has to do after a tap while placing counters, besides showing the new selection. */
sealed interface PlacementEffect {
    data object Nothing : PlacementEffect

    /** Apply [action] to the game (through [PlayLog.apply]). */
    data class Apply(
        val action: GameAction.PlaceCounter,
    ) : PlacementEffect

    /** Take [counter] back to the tray ([PlayLog.withdraw]). */
    data class Withdraw(
        val counter: CounterId,
    ) : PlacementEffect

    /** Zoom the camera in to the play level, centred on [hex]. */
    data class ZoomTo(
        val hex: HexCoord,
    ) : PlacementEffect
}

/** A new selection and what to do with it. */
data class PlacementOutcome(
    val selection: PlacementSelection,
    val effect: PlacementEffect = PlacementEffect.Nothing,
)

/**
 * The rules of the taps of the initial deployment and the reinforcements, as a pure function of the game and
 * the selection of the tray; the screen keeps the selection and carries out the effects. It decides no game
 * rule: what can go where comes from the ruleset
 * ([com.jesuslcorominas.mesademando.core.game.Ruleset.placements]) and every placement goes through the engine.
 *
 * With a type of counter chosen in the tray, a tap on one of its highlighted hexes places the next counter of
 * that type there, even on a hex that already holds counters placed in this phase. With none chosen, a tap on
 * a hex with counters placed in this phase takes the last of them back to the tray. Any other tap is the
 * screen's (it inspects the hex). Only the sides in [humanSides] are played here, and only in the phases whose
 * actions include [GameAction.PlaceCounter].
 */
class PlacementInteraction(
    private val humanSides: Set<Side>,
) {
    /** Whether the active side of [log] places its counters on this screen now. */
    fun canPlay(log: PlayLog): Boolean =
        log.state.activeSide in humanSides && PlacementPhase.of(log.context, log.state) != null

    /**
     * A tap on [hex] with [view], the [PlacementView] of [log] and [selection]. Below the play zoom
     * ([closeEnough] false) nothing is placed or withdrawn: a tap that would do it only asks to zoom in.
     */
    fun tap(
        log: PlayLog,
        view: PlacementView,
        selection: PlacementSelection,
        hex: HexCoord,
        closeEnough: Boolean,
    ): PlacementOutcome {
        if (!canPlay(log)) return PlacementOutcome(selection)
        val effect =
            if (view.picked != null) {
                if (hex !in view.targets) return PlacementOutcome(selection)
                PlacementEffect.Apply(GameAction.PlaceCounter(log.state.activeSide, view.picked, hex))
            } else {
                val counter = lastPlacedAt(log, hex) ?: return PlacementOutcome(selection)
                PlacementEffect.Withdraw(counter)
            }
        return PlacementOutcome(selection, if (closeEnough) effect else PlacementEffect.ZoomTo(hex))
    }

    /** The player chose [nation] in the tray: its counters show, with no type chosen. */
    fun pickNation(nation: NationId): PlacementSelection = PlacementSelection(nation = nation)

    /** The player tapped the [type] of counter in the tray: chosen, or dropped if it was already chosen. */
    fun pickType(
        selection: PlacementSelection,
        type: CounterType,
    ): PlacementSelection = selection.copy(type = if (selection.type == type) null else type)

    /**
     * [selection] as it holds on [log]: without its type when nothing of it is left to place there (used up,
     * or a phase that takes no placements), so a type that ran out neither keeps the taps nor «back».
     */
    fun current(
        log: PlayLog,
        selection: PlacementSelection,
    ): PlacementSelection =
        if (selection.type != null && PlacementView.of(log, selection)?.type == null) cancel(selection) else selection

    /** Back one step: drops the type chosen. */
    fun cancel(selection: PlacementSelection): PlacementSelection = selection.copy(type = null)

    /** The last counter placed in the open phase that is on [hex], if any. */
    private fun lastPlacedAt(
        log: PlayLog,
        hex: HexCoord,
    ): CounterId? = log.placedThisPhase.lastOrNull { log.state.locationOf(it) == CounterLocation.OnMap(hex) }
}

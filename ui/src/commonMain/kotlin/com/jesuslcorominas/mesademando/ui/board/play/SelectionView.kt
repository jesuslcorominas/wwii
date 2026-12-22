package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.CounterMark
import com.jesuslcorominas.mesademando.ui.board.MovePreview

/** What the board draws for a selection: the highlighted hexes and, while previewing, the move. */
data class SelectionView(
    val highlights: BoardHighlights,
    val preview: MovePreview?,
) {
    companion object {
        val NONE = SelectionView(BoardHighlights.NONE, null)

        /**
         * The selected hex (the counter's, or its carrier's), its targets split by kind (reach, the ones in
         * an enemy zone of control, landing coasts) and the route of the previewed target with the counter
         * drawn at its end when it lands on the board. While a route is edited, the hexes highlighted are
         * the ones that can be the next stop and the destination, and the stops already chosen are ringed
         * like the selected hex.
         */
        fun of(
            context: GameContext,
            state: GameState,
            selection: Selection,
        ): SelectionView {
            val picked = selection.pickedOrNull() ?: return NONE
            val editing =
                (
                    selection as? Selection.EditRoute
                        ?: (selection as? Selection.ConfirmWar)?.back as? Selection.EditRoute
                )?.edit
            val targets = picked.options.targets.values
            val highlights =
                if (editing != null) {
                    val inZone = editing.target.stopsInEnemyZone
                    BoardHighlights(
                        reach = if (inZone) editing.waypoints else editing.waypoints + editing.destination,
                        zoneOfControl = if (inZone) setOf(editing.destination) else emptySet(),
                        selected = setOf(picked.options.from) + editing.stops,
                    )
                } else {
                    BoardHighlights(
                        reach = targets.filter { it.kind != TargetKind.DISEMBARK && !it.stopsInEnemyZone }.hexes(),
                        zoneOfControl = targets.filter { it.kind == TargetKind.MOVE && it.stopsInEnemyZone }.hexes(),
                        landing = targets.filter { it.kind == TargetKind.DISEMBARK }.hexes(),
                        selected = setOf(picked.options.from),
                    )
                }
            val target = selection.previewOrNull()?.target
            val preview =
                target?.let {
                    val ghost = if (it.kind == TargetKind.EMBARK) null else markOf(context, state, picked)
                    MovePreview(it.route, ghost)
                }
            return SelectionView(highlights, preview)
        }

        private fun Collection<MoveTarget>.hexes(): Set<HexCoord> = mapTo(HashSet()) { it.hex }

        private fun markOf(
            context: GameContext,
            state: GameState,
            picked: Selection.Picked,
        ): CounterMark? {
            val counter = context.counter(picked.counter) ?: return null
            val side = state.sideOfOrNull(counter.nation) ?: return null
            if (state.locationOf(picked.counter) == null ||
                state.locationOf(picked.counter) is CounterLocation.Eliminated
            ) {
                return null
            }
            return CounterMark(counter.nation, side, counter.type)
        }
    }
}

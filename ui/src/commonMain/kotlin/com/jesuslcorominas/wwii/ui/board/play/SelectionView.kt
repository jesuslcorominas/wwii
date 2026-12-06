package com.jesuslcorominas.wwii.ui.board.play

import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.ui.board.BoardHighlights
import com.jesuslcorominas.wwii.ui.board.CounterMark
import com.jesuslcorominas.wwii.ui.board.MovePreview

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
         * drawn at its end when it lands on the board.
         */
        fun of(
            context: GameContext,
            state: GameState,
            selection: Selection,
        ): SelectionView {
            val picked =
                when (selection) {
                    is Selection.Picked -> selection
                    is Selection.Preview -> selection.picked
                    is Selection.ConfirmWar -> selection.preview.picked
                    Selection.None -> return NONE
                }
            val targets = picked.options.targets.values
            val highlights =
                BoardHighlights(
                    reach = targets.filter { it.kind != TargetKind.DISEMBARK && !it.stopsInEnemyZone }.hexes(),
                    zoneOfControl = targets.filter { it.kind == TargetKind.MOVE && it.stopsInEnemyZone }.hexes(),
                    landing = targets.filter { it.kind == TargetKind.DISEMBARK }.hexes(),
                    selected = setOf(picked.options.from),
                )
            val target =
                when (selection) {
                    is Selection.Preview -> selection.target
                    is Selection.ConfirmWar -> selection.preview.target
                    else -> null
                }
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

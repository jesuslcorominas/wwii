package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights

/** How many counters of [nation] are still to be placed. */
data class NationCount(
    val nation: NationId,
    val count: Int,
)

/** How many counters of [type] of the nation shown are still to be placed. */
data class TypeCount(
    val type: CounterType,
    val count: Int,
)

/**
 * What the board and the panel show while counters are placed: the tray of the active side ([nations], the
 * [groups] of the [nation] shown, the [type] chosen) and, with a type chosen, the counter that goes next
 * ([picked]) and the hexes where the ruleset lets it go ([targets]).
 */
data class PlacementView(
    val phase: PlacementPhase,
    /** Nations of the active side with counters to place, the one with the most first (by first counter id on a tie). */
    val nations: List<NationCount>,
    /** The nation shown in the tray, or null when nothing is left to place. */
    val nation: NationId?,
    /** Every type of counter, with how many of the nation shown are left. */
    val groups: List<TypeCount>,
    /** The type chosen, if it still has counters to place. */
    val type: CounterType?,
    /** The next counter of [type], in id order. */
    val picked: CounterId?,
    val targets: Set<HexCoord>,
    /** Counters still to be placed (the ones with no legal hex are not counted: they cannot be). */
    val remaining: Int,
    val canUndo: Boolean,
    /** Whether «automatic deployment» is offered: in the deployment, with something left to place. */
    val canPlaceAutomatically: Boolean,
) {
    val highlights: BoardHighlights get() = BoardHighlights(deployment = targets)

    companion object {
        /** The view of [log] with [selection], or null if the phase of [log] takes no placements. */
        fun of(
            log: PlayLog,
            selection: PlacementSelection,
        ): PlacementView? {
            val context = log.context
            val state = log.state
            val phase = PlacementPhase.of(log) ?: return null
            val offered = context.ruleset.placements(context, state)
            val byNation = LinkedHashMap<NationId, MutableList<CounterId>>()
            for (id in offered.keys.sortedBy { it.value }) {
                val nation = context.counter(id)?.nation ?: continue
                byNation.getOrPut(nation) { ArrayList() } += id
            }
            val nations =
                byNation
                    .map { (id, counters) -> NationCount(id, counters.size) }
                    .sortedByDescending { it.count }
            val nation = selection.nation?.takeIf { it in byNation } ?: nations.firstOrNull()?.nation
            val ofNation = nation?.let(byNation::get).orEmpty()
            val groups =
                CounterType.entries.map { type ->
                    TypeCount(type, ofNation.count { context.counter(it)?.type == type })
                }
            val type = selection.type?.takeIf { chosen -> groups.any { it.type == chosen && it.count > 0 } }
            val picked = type?.let { chosen -> ofNation.firstOrNull { context.counter(it)?.type == chosen } }
            return PlacementView(
                phase = phase,
                nations = nations,
                nation = nation,
                groups = groups,
                type = type,
                picked = picked,
                targets = picked?.let { offered[it]?.toSet() }.orEmpty(),
                remaining = offered.size,
                canUndo = log.canUndo,
                canPlaceAutomatically = phase == PlacementPhase.DEPLOYMENT && offered.isNotEmpty(),
            )
        }
    }
}

package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith

/**
 * The candidates of the combat phase for the active side: the enemy hexes worth offering as targets and the
 * counters that may join an attack. A cheap filter of the board (who has fought, who is next to whom); the
 * engine always has the last word through [Combat.preview], so the interface never decides that a combat
 * is legal.
 */
object CombatOptions {
    /**
     * Hexes holding a counter that is not of the active side nor of an allied one and has not fought, next
     * to a counter of the active side on the board that has not fought.
     */
    fun targets(
        context: GameContext,
        state: GameState,
    ): Set<HexCoord> {
        val ownHexes = ownReady(context, state).map { it.second }
        val targets = HashSet<HexCoord>()
        for ((id, location) in state.counters) {
            val hex = (location as? CounterLocation.OnMap)?.hex ?: continue
            if (state.combat.hasFought(id) || !isEnemy(context, state, id)) continue
            if (ownHexes.any { it.isAdjacentTo(hex) }) targets += hex
        }
        return targets
    }

    /** Counters of the active side on the board that have not fought and are next to one of [targets], by id. */
    fun attackers(
        context: GameContext,
        state: GameState,
        targets: Collection<HexCoord>,
    ): List<CounterId> =
        ownReady(context, state)
            .filter { (_, hex) -> targets.any { hex.isAdjacentTo(it) } }
            .map { it.first }

    /** Whether [counter] is of the active side, on the board and has not fought. */
    fun isReady(
        context: GameContext,
        state: GameState,
        counter: CounterId,
    ): Boolean = ownReady(context, state).any { it.first == counter }

    /**
     * The attack proposed against [targets]: the counters obliged to attack one of them first, then the
     * rest of [attackers] in id order. Each is kept only if the engine still accepts the combat with it and
     * the kind of combat does not change, so the proposal stops at the system's limit and never turns into
     * a combined attack on its own. If none is accepted, the first candidate, so the panel says why.
     */
    fun proposal(
        context: GameContext,
        state: GameState,
        targets: List<HexCoord>,
    ): List<CounterId> {
        val candidates = attackers(context, state, targets)
        if (candidates.isEmpty()) return emptyList()
        val obligations = Combat.openObligations(context, state)
        val obliged = candidates.filter { id -> obligations[id]?.any { it in targets } == true }
        val ordered = obliged + (candidates - obliged.toSet())
        val chosen = mutableListOf<CounterId>()
        var kind: BattleKind? = null
        for (id in ordered) {
            val preview = preview(context, state, targets, chosen + id)
            if (preview is CombatPreview.Legal && (kind == null || preview.battle.kind == kind)) {
                chosen += id
                kind = preview.battle.kind
            }
        }
        return chosen.ifEmpty { listOf(ordered.first()) }
    }

    fun preview(
        context: GameContext,
        state: GameState,
        targets: List<HexCoord>,
        attackers: List<CounterId>,
    ): CombatPreview = Combat.preview(context, state, GameAction.DeclareCombat(state.activeSide, targets, attackers))

    private fun ownReady(
        context: GameContext,
        state: GameState,
    ): List<Pair<CounterId, HexCoord>> =
        state.counters.entries
            .mapNotNull { (id, location) ->
                val hex = (location as? CounterLocation.OnMap)?.hex ?: return@mapNotNull null
                val nation = context.counter(id)?.nation ?: return@mapNotNull null
                if (state.sideOfOrNull(nation) != state.activeSide || state.combat.hasFought(id)) {
                    null
                } else {
                    id to hex
                }
            }.sortedBy { it.first.value }

    private fun isEnemy(
        context: GameContext,
        state: GameState,
        counter: CounterId,
    ): Boolean {
        val nation = context.counter(counter)?.nation ?: return false
        val side = state.sideOfOrNull(nation) ?: return true
        return !side.isAlliedWith(state.activeSide)
    }
}

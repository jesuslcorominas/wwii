package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain

/**
 * Combats of every kind on the real games of [RealGames.atCombat]. Turn 1 of Europe 1939 only brings
 * surface counters into contact, so an aircraft of the active side is put next to the target: with a land
 * counter that already touches it for a combined attack, or next to an enemy aircraft for an air combat.
 * Each set-up is checked with [Combat.preview] to be legal and of its kind.
 */
object RealCombats {
    /** A game, a legal combat on it ([action]) and its [kind]; for a combined attack, the pair. */
    data class Setup(
        val log: PlayLog,
        val action: GameAction.DeclareCombat,
        val kind: BattleKind,
        val surface: CounterId? = null,
        val air: CounterId? = null,
    ) {
        val target: HexCoord get() = action.targets.single()
    }

    /** One surface counter and one aircraft of the active side against a single enemy land counter. */
    fun combined(ruleset: String): Setup {
        val base = RealGames.atCombat(ruleset)
        val context = base.context
        val state = base.state
        val air = ownAir(base)
        for (target in CombatOptions.targets(context, state).sortedBy { it.q * 1000 + it.r }) {
            if (state.countersAt(target).size != 1) continue
            if (context.map.hex(target)?.mountain == true) continue
            val surface =
                CombatOptions.attackers(context, state, listOf(target)).firstOrNull {
                    context.counter(it)!!.type == CounterType.LAND
                } ?: continue
            val placed = placeNextTo(base, air, target) ?: continue
            val action = GameAction.DeclareCombat(placed.activeSide, listOf(target), listOf(surface, air))
            val setup = legal(base, placed, action, BattleKind.COMBINED, surface, air)
            if (setup != null) return setup
        }
        error("No combined attack on the real board of $ruleset")
    }

    /** An aircraft of the active side against a hex holding only enemy aircraft. */
    fun air(ruleset: String): Setup {
        val base = RealGames.atCombat(ruleset)
        val context = base.context
        val state = base.state
        val air = ownAir(base)
        val active = state.activeSide
        for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
            val hex = (location as? CounterLocation.OnMap)?.hex ?: continue
            val counter = context.counter(id)!!
            if (counter.type != CounterType.AIR || state.sideOfOrNull(counter.nation) == active) continue
            if (!state.isAtWar(counter.nation)) continue
            if (state.countersAt(hex).any { context.counter(it)!!.type != CounterType.AIR }) continue
            val placed = placeNextTo(base, air, hex) ?: continue
            val action = GameAction.DeclareCombat(active, listOf(hex), listOf(air))
            val setup = legal(base, placed, action, BattleKind.AIR, null, air)
            if (setup != null) return setup
        }
        error("No air combat on the real board of $ruleset")
    }

    private fun ownAir(base: PlayLog): CounterId {
        val context = base.context
        val state = base.state
        return state.counters.keys.sortedBy { it.value }.first { id ->
            val counter = context.counter(id)!!
            counter.type == CounterType.AIR &&
                state.sideOfOrNull(counter.nation) == state.activeSide &&
                state.locationOf(id) is CounterLocation.OnMap
        }
    }

    /** The state with [counter] moved to the first empty land hex next to [target], if any. */
    private fun placeNextTo(
        base: PlayLog,
        counter: CounterId,
        target: HexCoord,
    ): GameState? {
        val state = base.state
        val spot =
            base.context.map.hexes
                .sortedBy { it.coord.q * 1000 + it.coord.r }
                .firstOrNull {
                    it.coord.isAdjacentTo(target) && it.terrain == Terrain.LAND && state.countersAt(it.coord).isEmpty()
                } ?: return null
        return state.withCounter(counter, CounterLocation.OnMap(spot.coord))
    }

    private fun legal(
        base: PlayLog,
        placed: GameState,
        action: GameAction.DeclareCombat,
        kind: BattleKind,
        surface: CounterId?,
        air: CounterId?,
    ): Setup? {
        val preview = Combat.preview(base.context, placed, action) as? CombatPreview.Legal ?: return null
        if (preview.battle.kind != kind) return null
        return Setup(PlayLog.of(base.context, placed), action, kind, surface, air)
    }
}

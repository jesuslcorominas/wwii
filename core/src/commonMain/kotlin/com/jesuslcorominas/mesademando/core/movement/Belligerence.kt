package com.jesuslcorominas.mesademando.core.movement

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.diplomacy.Diplomacy
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith

/**
 * What movement needs to know about war and alliances: who exerts a zone of control on whom, which
 * territories a nation may enter and what entering one does. Kept behind this small interface so the
 * movement rules do not depend on how diplomacy is implemented.
 */
interface Belligerence {
    /** Whether counters of [a] and [b] fight each other now: both at war, on sides that are not allied. */
    fun areEnemies(
        state: GameState,
        a: NationId,
        b: NationId,
    ): Boolean

    /**
     * Whether a counter of [mover] may enter the territory of [owner]: always its own; allied ones while
     * [mover] is at war; a foreign one only if entering it is an aggression [mover] can commit. A nation out
     * of the war only moves in its own territory (and at sea, which belongs to no territory).
     */
    fun mayEnterTerritoryOf(
        context: GameContext,
        state: GameState,
        mover: NationId,
        owner: NationId,
    ): Boolean

    /** Applies the entry of a counter of [mover] into [hex]: an aggression when the territory is foreign. */
    fun enter(
        context: GameContext,
        state: GameState,
        mover: NationId,
        hex: HexCoord,
    ): ActionResult

    /**
     * This belligerence, but a counter may not enter the territory of a nation that is out of the war:
     * the moves it allows never bring a nation into the war. Meant for queries (a path that commits no new
     * aggression); a move is always applied with the belligerence of the rules.
     */
    fun withoutNewWars(): Belligerence = WithoutNewWars(this)
}

private class WithoutNewWars(
    private val base: Belligerence,
) : Belligerence by base {
    override fun mayEnterTerritoryOf(
        context: GameContext,
        state: GameState,
        mover: NationId,
        owner: NationId,
    ): Boolean {
        if (!base.mayEnterTerritoryOf(context, state, mover, owner)) return false
        if (owner == mover || state.isAtWar(owner)) return true
        val moving = state.sideOfOrNull(mover) ?: return false
        val owning = state.sideOfOrNull(owner) ?: return false
        return moving.isAlliedWith(owning)
    }

    override fun withoutNewWars(): Belligerence = this
}

/**
 * [Belligerence] of the diplomacy rules ([Diplomacy]): enemies are nations at war on sides that are not
 * allied; a counter may enter its own territory and, if its nation is at war, an allied one or any other
 * whose nation its own may attack ([Diplomacy.aggression]); and entering a hex is [Diplomacy.entry], which may bring a neutral or a
 * nation with a delayed entry into the war.
 */
object DiplomaticBelligerence : Belligerence {
    override fun areEnemies(
        state: GameState,
        a: NationId,
        b: NationId,
    ): Boolean {
        val first = state.nations[a] ?: return false
        val second = state.nations[b] ?: return false
        return first.atWar && second.atWar && !first.side.isAlliedWith(second.side)
    }

    override fun mayEnterTerritoryOf(
        context: GameContext,
        state: GameState,
        mover: NationId,
        owner: NationId,
    ): Boolean {
        if (owner == mover) return true
        if (!state.isAtWar(mover)) return false
        val moving = state.sideOfOrNull(mover) ?: return false
        val owning = state.sideOfOrNull(owner) ?: return false
        if (moving.isAlliedWith(owning)) return true
        return Diplomacy.aggression(context, state, mover, owner) is ActionResult.Applied
    }

    override fun enter(
        context: GameContext,
        state: GameState,
        mover: NationId,
        hex: HexCoord,
    ): ActionResult = Diplomacy.entry(context, state, mover, hex)
}

/**
 * Whether passing through a land hex counts as entering its territory (an aggression when it is
 * foreign). The single place that decides it: land and naval counters enter every land hex of their
 * path; aircraft only enter the territory of the hex where they end, so flying over a territory is not an
 * aggression.
 */
internal fun countsAsEntry(
    type: CounterType,
    isDestination: Boolean,
): Boolean = type != CounterType.AIR || isDestination

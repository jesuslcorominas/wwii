package com.jesuslcorominas.wwii.core.movement

import com.jesuslcorominas.wwii.core.catalog.CounterType
import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side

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
     * Whether a counter of [mover] may enter the territory of [owner]: always its own and allied ones;
     * a foreign one only if entering it is an aggression [mover] can commit.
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
}

/**
 * [Belligerence] read from the game state: war status and sides of [GameState.nations] and the delayed
 * entries of the rules. Entering a foreign territory is allowed when it would be a legal aggression, but
 * nobody joins the war yet: that is the job of the diplomacy rules (#16).
 */
object StateBelligerence : Belligerence {
    override fun areEnemies(
        state: GameState,
        a: NationId,
        b: NationId,
    ): Boolean {
        val first = state.nations[a] ?: return false
        val second = state.nations[b] ?: return false
        return first.atWar && second.atWar && !allied(first.side, second.side)
    }

    override fun mayEnterTerritoryOf(
        context: GameContext,
        state: GameState,
        mover: NationId,
        owner: NationId,
    ): Boolean {
        if (owner == mover) return true
        val moving = state.nations[mover] ?: return false
        val owning = state.nations[owner] ?: return false
        return when {
            allied(moving.side, owning.side) -> true
            !moving.atWar -> false
            owning.atWar || owning.side == Side.NEUTRAL -> true
            else ->
                context.ruleset.config.warEntry
                    .entryOf(owner)
                    ?.unlessAttacked == true
        }
    }

    override fun enter(
        context: GameContext,
        state: GameState,
        mover: NationId,
        hex: HexCoord,
    ): ActionResult = ActionResult.Applied(state)

    /** The same belligerent side, or the western allies and the USSR. Neutrals are allied with nobody. */
    private fun allied(
        a: Side,
        b: Side,
    ): Boolean =
        when {
            a == Side.NEUTRAL || b == Side.NEUTRAL -> false
            a == b -> true
            else -> a in ALLIES && b in ALLIES
        }

    private val ALLIES = setOf(Side.WESTERN_ALLIES, Side.USSR)
}

/**
 * Whether passing through a land hex counts as entering its territory (an aggression when it is
 * foreign). The single place that decides it: land and naval counters enter every land hex of their
 * path; aircraft only enter the territory of the hex where they end, so flying over a territory is not an
 * aggression (decision D25).
 */
internal fun countsAsEntry(
    type: CounterType,
    isDestination: Boolean,
): Boolean = type != CounterType.AIR || isDestination

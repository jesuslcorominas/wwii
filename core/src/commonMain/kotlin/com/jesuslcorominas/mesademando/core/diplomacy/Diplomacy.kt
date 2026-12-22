package com.jesuslcorominas.mesademando.core.diplomacy

import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.NationStatus
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith

/**
 * The diplomatic state of a game: who is at war, when nations with a delayed entry come in and which side
 * a neutral joins when it is attacked. Pure functions over [GameState], called by the rules: the turn
 * sequence at the start of each turn, movement when a counter enters a territory and combat when it
 * attacks. Nobody declares war by hand: aggression is a consequence of those actions, not an action.
 *
 * The delayed entries come from `context.ruleset.config.warEntry`; the side each neutral joins, from
 * the catalog (`Nation.joinsWhenAttacked`).
 */
object Diplomacy {
    /** Whether [nation] may attack: only nations at war can. */
    fun canAttack(
        state: GameState,
        nation: NationId,
    ): Boolean = state.isAtWar(nation)

    /**
     * [aggressor] attacks [target] (attacks one of its counters, or enters its territory):
     *
     * - rejected if either is not in the game, [aggressor] is not at war or they are allies;
     * - a neutral [target] joins the side its catalog row gives for the side of [aggressor] and enters
     *   the war;
     * - a [target] out of the war with a delayed entry that allows it enters the war on its side; one
     *   whose entry does not allow it is rejected ([DiplomacyRejection.CannotBeAttacked]);
     * - a [target] already at war: applied with no change and no event.
     */
    fun aggression(
        context: GameContext,
        state: GameState,
        aggressor: NationId,
        target: NationId,
    ): ActionResult {
        val attacker = state.nations[aggressor] ?: return reject(DiplomacyRejection.UnknownNation(aggressor))
        val defender = state.nations[target] ?: return reject(DiplomacyRejection.UnknownNation(target))
        if (!attacker.atWar) return reject(DiplomacyRejection.AggressorNotAtWar(aggressor))
        if (attacker.side.isAlliedWith(defender.side)) return reject(DiplomacyRejection.NotAnEnemy(aggressor, target))
        if (defender.atWar) return ActionResult.Applied(state)
        val cause = WarEntryCause.Attacked(aggressor)
        if (defender.side == Side.NEUTRAL) {
            val joins =
                context.catalog
                    .nation(target)
                    ?.joinsWhenAttacked
                    ?.get(attacker.side)
                    ?: return reject(DiplomacyRejection.CannotBeAttacked(target))
            return enterWar(state, target, joins, cause)
        }
        val entry =
            context.ruleset.config.warEntry
                .entryOf(target)
        return if (entry?.unlessAttacked == true) {
            enterWar(state, target, defender.side, cause)
        } else {
            reject(DiplomacyRejection.CannotBeAttacked(target))
        }
    }

    /**
     * A counter of [aggressor] enters [hex]. Nothing happens at sea or in the territory of its own nation
     * or an allied one; anywhere else it is an [aggression] against the nation of the territory.
     */
    fun entry(
        context: GameContext,
        state: GameState,
        aggressor: NationId,
        hex: HexCoord,
    ): ActionResult {
        val attacker = state.nations[aggressor] ?: return reject(DiplomacyRejection.UnknownNation(aggressor))
        val owner = context.map.territoryAt(hex)?.nation ?: return ActionResult.Applied(state)
        // Checked apart: neutrals are allied with nobody, not even with themselves.
        if (owner == aggressor) return ActionResult.Applied(state)
        val ownerSide = state.sideOfOrNull(owner)
        if (ownerSide != null && attacker.side.isAlliedWith(ownerSide)) return ActionResult.Applied(state)
        return aggression(context, state, aggressor, owner)
    }

    /**
     * What happens when [turn] starts: every nation out of the war whose delayed entry is due by [turn]
     * enters it on its side, in nation id order. Entries already made are not repeated. Entries due before the
     * first turn of the setup are not made either: they are part of how the scenario starts (see `GameEngine.start`),
     * and a nation the scenario starts out of the war stays out. Nations that do not take part never enter.
     */
    fun startOfTurn(
        context: GameContext,
        state: GameState,
        turn: Int,
    ): ActionResult.Applied {
        var current = state
        val events = mutableListOf<DiplomacyEvent>()
        for (entry in context.ruleset.config.warEntry.delayed) {
            val status = current.nations[entry.nation] ?: continue
            if (status.atWar || turn < entry.earliestTurn) continue
            if (entry.earliestTurn < context.setup.firstTurn || !context.setup.isActive(entry.nation)) continue
            current = current.withNation(entry.nation, status.copy(atWar = true))
            events += DiplomacyEvent.NationEnteredWar(entry.nation, status.side, WarEntryCause.Scheduled(turn))
        }
        return ActionResult.Applied(current, events)
    }

    /**
     * Territories of the nations fighting now on the side of [nation], in map order: where a nation off
     * the map (the United States) brings its reinforcements. The limits of invaded countries belong to
     * the reinforcement rules.
     */
    fun alliedTerritories(
        context: GameContext,
        state: GameState,
        nation: NationId,
    ): List<Territory> {
        val side = state.sideOfOrNull(nation) ?: return emptyList()
        if (side == Side.NEUTRAL) return emptyList()
        return context.map.territories.filter { state.sideOfOrNull(it.nation) == side }
    }

    private fun enterWar(
        state: GameState,
        nation: NationId,
        side: Side,
        cause: WarEntryCause,
    ): ActionResult =
        ActionResult.Applied(
            state.withNation(nation, NationStatus(side, atWar = true)),
            listOf(DiplomacyEvent.NationEnteredWar(nation, side, cause)),
        )

    private fun reject(reason: DiplomacyRejection) = ActionResult.Rejected(reason)
}

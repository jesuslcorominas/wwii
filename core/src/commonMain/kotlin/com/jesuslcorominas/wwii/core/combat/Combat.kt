package com.jesuslcorominas.wwii.core.combat

import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.Dice
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEvent
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.PhaseId
import com.jesuslcorominas.wwii.core.game.Rejection
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.transport.Transport

/**
 * The combat rules: whether a declared combat is legal, how it is resolved and how likely each result
 * is. Pure functions over a [GameContext] and a [GameState]; the combat system is the strategy that
 * `combat.system` picks ([CombatResolvers]), never a check of the preset.
 *
 * Combats are declared and resolved one by one in the combat phase. Each counter fights once per turn
 * of the active side, attacking or defending ([CombatLog]).
 */
object Combat {
    /**
     * Applies [action] if it is a legal combat in [combatPhase]: the aggression it implies, if any, then
     * the dice of [dice]. Every participant is logged as having fought and the losers that fall are
     * eliminated in order. Every check happens before the first die, so a rejection consumes nothing.
     */
    fun resolve(
        context: GameContext,
        state: GameState,
        action: GameAction.DeclareCombat,
        combatPhase: PhaseId,
        dice: Dice,
    ): ActionResult {
        if (state.phase != combatPhase) return ActionResult.Rejected(CombatRejection.NotCombatPhase(state.phase.value))
        val ready =
            when (val declared = BattleSetup.declare(context, state, action)) {
                is BattleSetup.Result.Illegal -> return ActionResult.Rejected(declared.reason)
                is BattleSetup.Result.Ready -> declared
            }
        val battle = ready.battle
        val outcome = ready.resolver.resolve(battle, DiceFaces(dice))
        val fighters = battle.attackers + battle.defenders
        var current = ready.state.copy(combat = CombatLog(ready.state.combat.fought + fighters.map { it.id }))
        val events = ready.events.toMutableList<GameEvent>()
        events +=
            CombatEvent.CombatResolved(
                kind = battle.kind,
                attackers = battle.attackers.map { it.id },
                defenders = battle.defenders.map { it.id },
                rounds = outcome.rounds,
                winner = outcome.winner,
                casualtyRolls = outcome.casualtyRolls,
            )
        val hexes = fighters.associate { it.id to it.hex }
        for (id in outcome.eliminated) {
            val eliminated = eliminate(current, id, hexes.getValue(id))
            current = eliminated.state
            events += eliminated.events
        }
        return ActionResult.Applied(current, events)
    }

    /**
     * What [action] would give, without throwing any die: the rejection it would get (the engine's checks
     * of the action's shape included), or the combat and its exact odds. It never throws. It does not look
     * at the phase, so the interface and the AI can plan at any time.
     */
    fun preview(
        context: GameContext,
        state: GameState,
        action: GameAction.DeclareCombat,
    ): CombatPreview =
        when (val declared = BattleSetup.declare(context, state, action)) {
            is BattleSetup.Result.Illegal -> CombatPreview.Illegal(declared.reason)
            is BattleSetup.Result.Ready -> CombatPreview.Legal(declared.battle, declared.resolver.odds(declared.battle))
        }

    /**
     * Why the combat phase cannot close yet: a counter that stopped in an enemy zone of control is still on
     * the board, has not fought and has open targets (hexes with an enemy that has not fought). Null when
     * every obligation is met.
     */
    fun closePhase(
        context: GameContext,
        state: GameState,
    ): Rejection? {
        for ((counter, targets) in state.movement.mustAttack.entries
            .sortedBy { it.key.value }) {
            if (state.locationOf(counter) !is CounterLocation.OnMap || state.combat.hasFought(counter)) continue
            val open = BattleSetup.openTargets(context, state, counter, targets)
            if (open.isNotEmpty()) return CombatRejection.UnfulfilledObligation(counter, open)
        }
        return null
    }

    /**
     * The single place where combat removes a counter from the game. A carrier takes its cargo with it
     * ([Transport.eliminateWithCargo]): its `CargoLost` comes right after the counter's own event.
     */
    private fun eliminate(
        state: GameState,
        counter: CounterId,
        hex: HexCoord,
    ): ActionResult.Applied {
        val eliminated = Transport.eliminateWithCargo(state, counter)
        return ActionResult.Applied(
            eliminated.state,
            listOf(CombatEvent.CounterEliminated(counter, hex)) + eliminated.events,
        )
    }

    /** The faces of a combat thrown with the game's dice, so they are recorded and replayed. */
    private class DiceFaces(
        private val dice: Dice,
    ) : FaceSource {
        override fun roll(faces: List<Int>): Int = faces[dice.roll(faces.size) - 1]
    }
}

/** What a declared combat would give, from [Combat.preview]. */
sealed interface CombatPreview {
    data class Illegal(
        val reason: Rejection,
    ) : CombatPreview

    data class Legal(
        val battle: Battle,
        val odds: CombatOdds,
    ) : CombatPreview
}

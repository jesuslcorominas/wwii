package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.Dice
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import com.jesuslcorominas.mesademando.core.transport.Transport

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
     * eliminated in order. With `loser = retreat` the losers left standing retreat ([Retreat]) and, if the
     * attacker won and `winnerMayAdvance`, the advance into the emptied targets stays open until the next
     * combat or the end of the phase ([advance]). A legal combat closes the advance the previous one left.
     * Every check happens before the first die, so a rejection consumes nothing.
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
        val faces = DiceFaces(dice)
        val outcome = ready.resolver.resolve(battle, faces)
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
        val winner = outcome.winner ?: return ActionResult.Applied(current, events)
        when (val loser = context.ruleset.config.combat.loser) {
            LoserOutcome.Eliminated -> Unit
            is LoserOutcome.Retreat -> {
                val (losers, threats) =
                    when (winner) {
                        CombatWinner.ATTACKER -> battle.defenders to battle.attackers
                        CombatWinner.DEFENDER -> battle.attackers to battle.defenders
                    }
                val retreated =
                    Retreat.apply(
                        context = context,
                        state = current,
                        losers = losers.map { it.id },
                        threats = threats.map { it.hex },
                        rule = loser,
                        source = faces,
                        eliminate = ::eliminate,
                    )
                current = retreated.state
                events += retreated.events
                if (winner == CombatWinner.ATTACKER && loser.winnerMayAdvance) {
                    val open = openAdvance(current, action, battle)
                    current = current.copy(combat = current.combat.copy(pendingAdvance = open))
                }
            }
        }
        return ActionResult.Applied(current, events)
    }

    /** The targets left empty and the attackers still on the board, or null if either is missing. */
    private fun openAdvance(
        state: GameState,
        action: GameAction.DeclareCombat,
        battle: Battle,
    ): PendingAdvance? {
        val hexes = action.targets.filter { state.countersAt(it).isEmpty() }
        val counters = battle.attackers.map { it.id }.filter { state.locationOf(it) is CounterLocation.OnMap }
        return if (hexes.isEmpty() || counters.isEmpty()) null else PendingAdvance(hexes, counters)
    }

    /**
     * Applies [action] if the last combat left its advance open and the phase is [combatPhase]: see
     * [Advance]. No die is thrown, and a rejection changes nothing.
     */
    fun advance(
        context: GameContext,
        state: GameState,
        action: GameAction.AdvanceAfterCombat,
        combatPhase: PhaseId,
    ): ActionResult = Advance.resolve(context, state, action, combatPhase)

    /** The end of the combat phase closes the advance left open, if any. */
    fun closeAdvance(state: GameState): GameState {
        if (state.combat.pendingAdvance == null) return state
        return state.copy(combat = state.combat.copy(pendingAdvance = null))
    }

    /**
     * What [action] would give, without throwing any die: the rejection it would get (the engine's checks
     * of the action's shape included), or the combat, its exact odds and the events of the aggression it
     * implies (a nation entering the war), which come before any die. It never throws. It does not look
     * at the phase, so the interface and the AI can plan at any time.
     */
    fun preview(
        context: GameContext,
        state: GameState,
        action: GameAction.DeclareCombat,
    ): CombatPreview =
        when (val declared = BattleSetup.declare(context, state, action)) {
            is BattleSetup.Result.Illegal -> CombatPreview.Illegal(declared.reason)
            is BattleSetup.Result.Ready ->
                CombatPreview.Legal(declared.battle, declared.resolver.odds(declared.battle), declared.events)
        }

    /**
     * Why the combat phase cannot close yet: a counter that stopped in an enemy zone of control is still on
     * the board, has not fought and has open targets (hexes with an enemy that has not fought), one of which
     * at least it may attack alone. Null when every obligation is met or has lapsed.
     */
    fun closePhase(
        context: GameContext,
        state: GameState,
    ): Rejection? =
        openObligations(context, state).entries.firstOrNull()?.let { (counter, open) ->
            CombatRejection.UnfulfilledObligation(counter, open)
        }

    /**
     * The zone of control obligations still open, in counter id order: each counter that stopped in an enemy
     * zone of control, is still on the board and has not fought, with its open targets (hexes of its list
     * with an enemy that has not fought). An obligation lapses when the counter alone may attack none of its
     * open targets: it never asks for air support to make an attack possible. The combat phase closes when it is
     * empty ([closePhase]).
     */
    fun openObligations(
        context: GameContext,
        state: GameState,
    ): Map<CounterId, List<HexCoord>> {
        val open = LinkedHashMap<CounterId, List<HexCoord>>()
        for ((counter, targets) in state.movement.mustAttack.entries
            .sortedBy { it.key.value }) {
            if (state.locationOf(counter) !is CounterLocation.OnMap || state.combat.hasFought(counter)) continue
            val hexes = BattleSetup.openTargets(context, state, counter, targets)
            if (hexes.any { BattleSetup.canFight(context, state, counter, it) }) open[counter] = hexes
        }
        return open
    }

    /**
     * Whether [counter] could attack [hex] on its own right now, leaving aside its zone of control obligations:
     * a land counter cannot attack a hex held only by aircraft, for instance. A counter with an open obligation
     * meets it by attacking one of its open targets for which this holds.
     */
    fun canAttackAlone(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        hex: HexCoord,
    ): Boolean = BattleSetup.canFight(context, state, counter, hex)

    /**
     * The largest group of [targets] that [counter] alone may attack, in their order: with `all_engaged`, the
     * combat that meets its obligation when attacking all of them is not legal. Empty when it may attack none.
     */
    internal fun largestObligedGroup(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        targets: List<HexCoord>,
    ): List<HexCoord> = BattleSetup.largestGroup(context, state, counter, targets)

    /**
     * The single place where combat removes a counter from the game. A carrier takes its cargo with it
     * ([Transport.eliminateWithCargo]): its `CargoLost` comes right after the counter's own event.
     */
    internal fun eliminate(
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

    /** A legal combat: its [battle], its [odds] and the [events] of the aggression it implies, if any. */
    data class Legal(
        val battle: Battle,
        val odds: CombatOdds,
        val events: List<GameEvent> = emptyList(),
    ) : CombatPreview
}

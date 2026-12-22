package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.diplomacy.Diplomacy
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.Terrain

/**
 * The advance of the winner after a combat (`loser.winnerMayAdvance`): while the advance the last combat
 * left open lasts ([PendingAdvance]), each surviving attacker of that combat may move into one of the
 * emptied targets next to it, if it can stand there (land on land, naval on sea, aircraft anywhere but a
 * lake). Entering the hex goes through diplomacy as a move does. One counter per hex and each counter
 * advances once. The counter has already fought, so the advance obliges it to nothing. Every check
 * happens before the state changes and no die is thrown: a rejection changes nothing.
 */
internal object Advance {
    fun resolve(
        context: GameContext,
        state: GameState,
        action: GameAction.AdvanceAfterCombat,
        combatPhase: PhaseId,
    ): ActionResult {
        if (state.phase != combatPhase) return reject(CombatRejection.NotCombatPhase(state.phase.value))
        val open = state.combat.pendingAdvance ?: return reject(CombatRejection.NoAdvanceOpen)
        val id = action.counter
        if (id !in open.counters) return reject(CombatRejection.NotAnAdvancer(id))
        val hex = action.hex
        if (hex !in open.hexes ||
            state.countersAt(hex).isNotEmpty()
        ) {
            return reject(CombatRejection.NotAnAdvanceHex(hex))
        }
        val counter = context.counter(id) ?: return reject(EngineRejection.UnknownCounter(id))
        val from =
            (state.locationOf(id) as? CounterLocation.OnMap)?.hex ?: return reject(CombatRejection.NotOnMap(id))
        if (!from.isAdjacentTo(hex)) return reject(CombatRejection.NotAdjacent(id, hex))
        val terrain = context.map.hex(hex)?.terrain ?: return reject(EngineRejection.HexNotOnMap(hex))
        val fits =
            when (counter.type) {
                CounterType.LAND -> terrain == Terrain.LAND
                CounterType.NAVAL -> terrain == Terrain.SEA
                CounterType.AIR -> terrain != Terrain.LAKE
            }
        if (!fits) return reject(CombatRejection.WrongTerrain(id, hex))
        val entered =
            when (val entry = Diplomacy.entry(context, state, counter.nation, hex)) {
                is ActionResult.Rejected -> return entry
                is ActionResult.Applied -> entry
            }
        val moved = entered.state.withCounter(id, CounterLocation.OnMap(hex))
        return ActionResult.Applied(
            moved.copy(combat = moved.combat.copy(pendingAdvance = open.after(id, hex))),
            entered.events + CombatEvent.CounterAdvanced(id, from, hex),
        )
    }

    private fun reject(reason: Rejection) = ActionResult.Rejected(reason)
}

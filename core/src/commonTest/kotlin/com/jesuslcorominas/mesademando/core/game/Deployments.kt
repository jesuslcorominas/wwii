package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.Placement

/**
 * [state] with every counter of the deployment of a playing side put on the first legal hex of its
 * territory, as if each side had placed it, and the position unchanged. Neutral counters stay pending:
 * the engine places them when the last side closes the deployment.
 *
 * Shared by the tests that walk a game of [StandardRuleset] from turn 0 and are not about the deployment.
 */
fun GameEngine.withDeploymentPlaced(state: GameState): GameState {
    var placed = state
    for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
        val pending = location as? CounterLocation.PendingDeployment ?: continue
        val counter = context.counter(id) ?: continue
        val side = placed.sideOfOrNull(counter.nation) ?: continue
        if (side == Side.NEUTRAL) continue
        val hex =
            Placement.deploymentHexes(context, placed, pending.territory, counter.type, side).firstOrNull() ?: continue
        placed = placed.withCounter(id, CounterLocation.OnMap(hex))
    }
    return placed
}

/** The initial state of a game started with [seed], with the deployment of the playing sides placed. */
fun GameEngine.startPlaced(seed: Long): GameState = withDeploymentPlaced(start(seed))

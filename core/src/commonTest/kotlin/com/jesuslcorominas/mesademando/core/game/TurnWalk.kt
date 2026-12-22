package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.nation.Side

/** A position of a walked campaign with the order of its turn. */
data class WalkedPosition(
    val position: TurnPosition,
    val order: List<Side>,
)

/**
 * Every position of a campaign of [lastTurn] turns, as the engine walks it: each new turn is started with
 * dice drawn from [seed], in order.
 */
fun TurnSequence.walk(
    lastTurn: Int,
    seed: Long = 1,
): List<WalkedPosition> {
    val dice = Dice(RngState.seeded(seed))
    val start = first()
    var current = WalkedPosition(start.position, start.order)
    val walked = mutableListOf(current)
    while (true) {
        current =
            when (val step = next(current.position, current.order, lastTurn) ?: break) {
                is TurnStep.Within -> current.copy(position = step.position)
                is TurnStep.NewTurn ->
                    startTurn(
                        step.turn,
                        current.order,
                        dice,
                    ).let { WalkedPosition(it.position, it.order) }
                TurnStep.CampaignOver -> break
            }
        walked += current
    }
    return walked
}

/** Order of the sides in each turn of the walk (turn 0 is the deployment), checked against the positions. */
fun List<WalkedPosition>.ordersByTurn(): Map<Int, List<Side>> =
    groupBy { it.position.turn }.mapValues { (turn, positions) ->
        val order = positions.first().order
        check(positions.all { it.order == order }) { "The order changed within turn $turn" }
        check(positions.map { it.position.side }.distinct() == order) { "Turn $turn was not played in $order" }
        order
    }

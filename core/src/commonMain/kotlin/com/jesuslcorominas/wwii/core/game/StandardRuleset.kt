package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.catalog.Nation
import com.jesuslcorominas.wwii.core.diplomacy.Diplomacy
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.InitiativeOrder
import com.jesuslcorominas.wwii.core.ruleset.InitiativeRoll
import com.jesuslcorominas.wwii.core.ruleset.RulesConfig
import com.jesuslcorominas.wwii.core.ruleset.TurnOrder
import com.jesuslcorominas.wwii.core.ruleset.TurnOrderRule

/**
 * The ruleset of the game: one implementation for every preset, driven by [config]. Classic and advanced
 * are the same code with different values; each rule reads the part of [config] it needs.
 *
 * Today it covers what the engine already has: the turn sequence (phases, order and initiative), who
 * starts at war and the delayed entries. Every other action is still [EngineRejection.NotSupported] until its issue (movement, combat, transport…) arrives.
 */
class StandardRuleset(
    override val config: RulesConfig,
) : Ruleset {
    override val id: RulesetId = ID

    override val turnSequence: TurnSequence = ScheduledTurnSequence(config.turnOrder, PHASES, DEPLOYMENT)

    /** Nations with a delayed entry start out of the war; the rest, as by default. */
    override fun atWarAtStart(nation: Nation): Boolean =
        super.atWarAtStart(nation) && config.warEntry.entryOf(nation.id) == null

    /** When the next phase belongs to a new turn, the delayed entries due by then enter the war. */
    override fun onPhaseEnd(
        context: GameContext,
        state: GameState,
        dice: Dice,
    ): ActionResult {
        val step = turnSequence.next(state.position, state.turnOrder, context.setup.turns)
        return if (step is TurnStep.NewTurn) {
            Diplomacy.startOfTurn(context, state, step.turn)
        } else {
            ActionResult.Applied(state)
        }
    }

    companion object {
        val ID = RulesetId("standard")

        /** Turn 0: each side places its initial deployment. */
        val DEPLOYMENT = PhaseId("deployment")
        val REINFORCEMENTS = PhaseId("reinforcements")
        val MOVEMENT = PhaseId("movement")
        val COMBAT = PhaseId("combat")

        /** Closes the turn of the side; end-of-turn effects hook on it. */
        val END = PhaseId("end")

        /** Phases each side plays in its turn, in order. */
        val PHASES = listOf(REINFORCEMENTS, MOVEMENT, COMBAT, END)
    }
}

/**
 * A turn sequence that follows a [TurnOrder]: in turn 0 each side places its deployment in the reference
 * order of turn 1; from turn 1 to the last, the sides play every phase of [phases] in the order of their
 * turn. A [TurnOrderRule.Fixed] turn always has the same order; in a [TurnOrderRule.Initiative] turn each
 * side rolls the die of the rule when the turn starts, and [InitiativeOrder] turns the rolls into the order.
 */
class ScheduledTurnSequence(
    val order: TurnOrder,
    phases: List<PhaseId>,
    deploymentPhase: PhaseId,
) : PhasedTurnSequence(phases, deploymentPhase) {
    override fun deploymentOrder(): List<Side> = order.ruleFor(1).sides

    override fun fits(
        turn: Int,
        order: List<Side>,
    ): Boolean {
        if (turn == DEPLOYMENT_TURN) return order == deploymentOrder()
        return when (val rule = this.order.ruleFor(turn)) {
            is TurnOrderRule.Fixed -> order == rule.sides
            is TurnOrderRule.Initiative -> order.size == rule.sides.size && order.toSet() == rule.sides.toSet()
        }
    }

    override fun startTurn(
        turn: Int,
        previousOrder: List<Side>,
        dice: Dice,
    ): TurnStart =
        when (val rule = order.ruleFor(turn)) {
            is TurnOrderRule.Fixed -> TurnStart(startOf(turn, rule.sides), rule.sides)
            is TurnOrderRule.Initiative -> {
                val rolls = rule.sides.map { InitiativeRoll(it, rule.faces[dice.roll(rule.faces.size) - 1]) }
                val played = InitiativeOrder.resolve(rolls, previousOrder, rule.tieBreak)
                TurnStart(startOf(turn, played), played, rolls)
            }
        }
}

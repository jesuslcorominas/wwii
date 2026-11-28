package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.catalog.Nation
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.RulesConfig
import com.jesuslcorominas.wwii.core.ruleset.TurnOrder
import com.jesuslcorominas.wwii.core.ruleset.TurnOrderRule

/**
 * The ruleset of the game: one implementation for every preset, driven by [config]. Classic and advanced
 * are the same code with different values; each rule reads the part of [config] it needs.
 *
 * Today it covers what the engine already has: the turn order and who starts at war. Every other action
 * is still [EngineRejection.NotSupported] until its issue (movement, combat, transport…) arrives.
 */
class StandardRuleset(
    override val config: RulesConfig,
) : Ruleset {
    override val id: RulesetId = ID

    override val turnSequence: TurnSequence = ScheduledTurnSequence(config.turnOrder, PHASES, DEPLOYMENT)

    /** Nations with a delayed entry start out of the war; the rest, as by default. */
    override fun atWarAtStart(nation: Nation): Boolean =
        super.atWarAtStart(nation) && config.warEntry.entryOf(nation.id) == null

    companion object {
        val ID = RulesetId("standard")

        val DEPLOYMENT = PhaseId("deployment")
        val MOVEMENT = PhaseId("movement")
        val COMBAT = PhaseId("combat")

        /** Phases each side plays in its turn. Provisional: the turn sequence issue (#9) fixes them. */
        val PHASES = listOf(MOVEMENT, COMBAT)
    }
}

/**
 * A turn sequence that follows a [TurnOrder]: in turn 0 each side places its deployment in the order of
 * turn 1; from turn 1 to the last, the sides of [TurnOrder.ruleFor] play every phase of [phases] in turn.
 *
 * A [TurnOrderRule.Initiative] segment uses the reference order of its sides: rolling for initiative
 * needs dice and arrives with the turn sequence issue (#9).
 */
class ScheduledTurnSequence(
    val order: TurnOrder,
    val phases: List<PhaseId>,
    val deploymentPhase: PhaseId,
) : TurnSequence {
    init {
        require(phases.isNotEmpty()) { "A turn sequence needs at least one phase" }
        require(phases.distinct().size == phases.size) { "Phases must not repeat" }
        require(deploymentPhase !in phases) { "The deployment phase must not be one of the turn phases" }
    }

    override fun first(): TurnPosition = TurnPosition(DEPLOYMENT_TURN, sidesOf(1).first(), deploymentPhase)

    override fun next(
        current: TurnPosition,
        lastTurn: Int,
    ): TurnPosition? {
        val sides = sidesOf(current.turn)
        val sideIndex = sides.indexOf(current.side)
        require(sideIndex >= 0) { "Side ${current.side} does not play in turn ${current.turn}" }
        val nextSide = sides.getOrNull(sideIndex + 1)
        if (current.turn == DEPLOYMENT_TURN) {
            return when {
                nextSide != null -> TurnPosition(DEPLOYMENT_TURN, nextSide, deploymentPhase)
                lastTurn >= 1 -> TurnPosition(1, sidesOf(1).first(), phases.first())
                else -> null
            }
        }
        val phaseIndex = phases.indexOf(current.phase)
        require(phaseIndex >= 0) { "Phase ${current.phase} is not in this sequence" }
        return when {
            phaseIndex + 1 < phases.size -> current.copy(phase = phases[phaseIndex + 1])
            nextSide != null -> TurnPosition(current.turn, nextSide, phases.first())
            current.turn < lastTurn -> TurnPosition(current.turn + 1, sidesOf(current.turn + 1).first(), phases.first())
            else -> null
        }
    }

    /** Sides playing in [turn], in order. */
    fun sidesOf(turn: Int): List<Side> = order.ruleFor(turn).sides

    private companion object {
        const val DEPLOYMENT_TURN = FixedTurnSequence.DEPLOYMENT_TURN
    }
}

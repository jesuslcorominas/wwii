package com.jesuslcorominas.wwii.core.game

import com.jesuslcorominas.wwii.core.catalog.Nation
import com.jesuslcorominas.wwii.core.catalog.NationRole
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.RulesConfig

/**
 * The rules a game is played with: the extension point of the engine. Every rule that differs between
 * rulesets lives behind this interface, never in an `if (classic)` inside the engine.
 *
 * The engine checks what is common to every ruleset (right side, existing counters and hexes, own
 * counters) and advances phases with [turnSequence]; everything else goes through [resolve].
 */
interface Ruleset {
    val id: RulesetId

    /**
     * The values of every rule that differs between rulesets. Rules read them here, never by asking
     * which preset is played. The engine saves them with the game and refuses a state played with others.
     */
    val config: RulesConfig

    /** Order of turns, sides and phases. */
    val turnSequence: TurnSequence

    /** Whether [nation] is at war when the game starts. By default, every nation that is not neutral or late entry. */
    fun atWarAtStart(nation: Nation): Boolean = nation.role != NationRole.NEUTRAL && !nation.lateEntry

    /** Runs when the active side ends a phase, before the next one starts. By default, nothing happens. */
    fun onPhaseEnd(
        context: GameContext,
        state: GameState,
        dice: Dice,
    ): ActionResult = ActionResult.Applied(state)

    /**
     * Applies every action but [GameAction.EndPhase], which the engine handles. [action] has already
     * passed the structural checks. All randomness must come from [dice]. By default every action is
     * rejected as [EngineRejection.NotSupported].
     */
    fun resolve(
        context: GameContext,
        state: GameState,
        action: GameAction,
        dice: Dice,
    ): ActionResult = ActionResult.Rejected(EngineRejection.NotSupported(action, id))
}

/** Order of turns, sides and phases of a ruleset. */
interface TurnSequence {
    /** Where a new game starts. */
    fun first(): TurnPosition

    /** What follows [current] in a campaign of [lastTurn] turns, or null when nothing does. */
    fun next(
        current: TurnPosition,
        lastTurn: Int,
    ): TurnPosition?
}

/**
 * A turn sequence with a fixed order: in turn 0, each side of [sides] places its initial deployment in
 * [deploymentPhase]; from turn 1 to the last, each side plays every phase of [phases] in turn.
 */
class FixedTurnSequence(
    val sides: List<Side>,
    val phases: List<PhaseId>,
    val deploymentPhase: PhaseId,
) : TurnSequence {
    init {
        require(sides.isNotEmpty()) { "A turn sequence needs at least one side" }
        require(sides.distinct().size == sides.size) { "Sides must not repeat" }
        require(phases.isNotEmpty()) { "A turn sequence needs at least one phase" }
        require(phases.distinct().size == phases.size) { "Phases must not repeat" }
        require(deploymentPhase !in phases) { "The deployment phase must not be one of the turn phases" }
    }

    override fun first(): TurnPosition = TurnPosition(DEPLOYMENT_TURN, sides.first(), deploymentPhase)

    override fun next(
        current: TurnPosition,
        lastTurn: Int,
    ): TurnPosition? {
        val sideIndex = sides.indexOf(current.side)
        require(sideIndex >= 0) { "Side ${current.side} is not in this sequence" }
        val nextSide = sides.getOrNull(sideIndex + 1)
        if (current.turn == DEPLOYMENT_TURN) {
            return when {
                nextSide != null -> TurnPosition(DEPLOYMENT_TURN, nextSide, deploymentPhase)
                lastTurn >= 1 -> TurnPosition(1, sides.first(), phases.first())
                else -> null
            }
        }
        val phaseIndex = phases.indexOf(current.phase)
        require(phaseIndex >= 0) { "Phase ${current.phase} is not in this sequence" }
        return when {
            phaseIndex + 1 < phases.size -> current.copy(phase = phases[phaseIndex + 1])
            nextSide != null -> TurnPosition(current.turn, nextSide, phases.first())
            current.turn < lastTurn -> TurnPosition(current.turn + 1, sides.first(), phases.first())
            else -> null
        }
    }

    companion object {
        const val DEPLOYMENT_TURN = 0
    }
}

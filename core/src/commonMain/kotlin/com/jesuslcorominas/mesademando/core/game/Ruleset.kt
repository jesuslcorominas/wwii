package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.Nation
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.NationRole
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeRoll
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import kotlin.reflect.KClass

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

    /** Order of turns, sides and phases of the whole campaign. */
    val turnSequence: TurnSequence

    /**
     * Order of turns, sides and phases of a game of [setup]: the one of [turnSequence] adapted to the first turn
     * and the active nations of a scenario. `GameContext` keeps it; the engine and the players read it there. By
     * default, [turnSequence]. A ruleset that delegates to another (`by`) and overrides [turnSequence] has to
     * override this too: the delegate would answer with its own sequence.
     */
    fun turnSequenceFor(
        setup: GameSetup,
        catalog: NationCatalog,
    ): TurnSequence = turnSequence

    /** Whether [nation] is at war when the game starts. By default, every nation that is not neutral or late entry. */
    fun atWarAtStart(nation: Nation): Boolean = nation.role != NationRole.NEUTRAL && !nation.lateEntry

    /**
     * Whether [nation] places its initial deployment at the start. By default, yes; a ruleset may defer it
     * (its counters then start in [CounterLocation.Reserve] and arrive later as reinforcements).
     */
    fun deploysAtStart(
        setup: GameSetup,
        nation: NationId,
    ): Boolean = true

    /**
     * Runs when the active side ends a phase, before the next one starts. [step] is what comes next, as the
     * engine already worked it out from [turnSequence]. By default, nothing happens.
     */
    fun onPhaseEnd(
        context: GameContext,
        state: GameState,
        step: TurnStep,
        dice: Dice,
    ): ActionResult = ActionResult.Applied(state)

    /**
     * The kinds of action, besides [GameAction.EndPhase] and [GameAction.LoseTurn], that [phase] can accept:
     * what a player may do in it. A query for the players (the interface and the AI) so that they never compare
     * phase ids; whether a given action is legal is still up to [resolve]. By default, none.
     */
    fun actionsIn(phase: PhaseId): Set<KClass<out GameAction>> = emptySet()

    /**
     * What the active side may place now with [GameAction.PlaceCounter], by counter id, with the hexes where
     * [resolve] accepts each one; empty in a phase without placements. A query for the players, so that
     * they offer exactly what the rules accept. By default, nothing.
     */
    fun placements(
        context: GameContext,
        state: GameState,
    ): Map<CounterId, List<HexCoord>> = emptyMap()

    /**
     * Applies every action but [GameAction.EndPhase] and [GameAction.LoseTurn], which the engine handles.
     * [action] has already passed the structural checks. All randomness must come from [dice]. By default every
     * action is rejected as [EngineRejection.NotSupported].
     */
    fun resolve(
        context: GameContext,
        state: GameState,
        action: GameAction,
        dice: Dice,
    ): ActionResult = ActionResult.Rejected(EngineRejection.NotSupported(action, id))

    /**
     * [state] without what the active side still owes before it may close its phase, other than placing: a
     * side that loses its turn ([GameAction.LoseTurn]) is let off. By default, it owes nothing.
     */
    fun withoutObligations(state: GameState): GameState = state

    /**
     * Whether [phase] has nothing for anyone to do, so the interface closes it as soon as it starts (still
     * with [GameAction.EndPhase], so the saved game holds it). By default, none.
     */
    fun closesItself(phase: PhaseId): Boolean = false
}

/**
 * Order of turns, sides and phases of a ruleset. The order the sides play in a turn is part of the game
 * state ([GameState.turnOrder]): it is decided once when the turn starts ([startTurn], which may roll
 * dice) and [next] only walks it, so walking stays pure.
 */
interface TurnSequence {
    /** Where a new game starts, with the order of the initial deployment. No dice: nothing is rolled yet. */
    fun first(): TurnStart

    /**
     * What follows [current], played in [order], in a campaign of [lastTurn] turns: the next phase or side
     * of the same turn, the start of a new turn, [TurnStep.CampaignOver] after the last phase of the last
     * turn, or null when the position is one [check] does not accept.
     */
    fun next(
        current: TurnPosition,
        order: List<Side>,
        lastTurn: Int,
    ): TurnStep?

    /**
     * Starts [turn], a campaign turn (1 to the last) that [next] announced: decides its order (rolling with
     * [dice] if the rules say so) and its first position.
     */
    fun startTurn(
        turn: Int,
        previousOrder: List<Side>,
        dice: Dice,
    ): TurnStart

    /** Why [position] with [order] cannot happen in a campaign of [lastTurn] turns, or null if it can. */
    fun check(
        position: TurnPosition,
        order: List<Side>,
        lastTurn: Int,
    ): PositionIssue?

    /**
     * Phases each side plays in [turn], in order: what the interface lists so the person knows what is done
     * and what comes. Pure; it does not say whether [turn] is in range ([check] does).
     *
     * No default: the phases are data of each ruleset, and an empty or made-up list would show the person a
     * turn that is not the one being played, without failing anywhere.
     */
    fun phasesOf(turn: Int): List<PhaseId>
}

/** The start of a turn: its first [position], the [order] of its sides and the initiative rolled, if any. */
data class TurnStart(
    val position: TurnPosition,
    val order: List<Side>,
    val initiative: List<InitiativeRoll> = emptyList(),
)

/** What comes after a position. */
sealed interface TurnStep {
    /** Another phase or side of the same turn. */
    data class Within(
        val position: TurnPosition,
    ) : TurnStep

    /** [turn] starts: its order is decided by [TurnSequence.startTurn]. */
    data class NewTurn(
        val turn: Int,
    ) : TurnStep

    /** The last turn of the campaign has ended and the rules do not go on: the game ends. */
    data object CampaignOver : TurnStep
}

/** Why a position of a state cannot happen in the turn sequence of the ruleset. */
sealed interface PositionIssue {
    val message: String

    data class TurnOutOfRange(
        val turn: Int,
        val lastTurn: Int,
        /** First turn played after the deployment: turns 1 to the one before it are out of range too. */
        val firstTurn: Int = 1,
    ) : PositionIssue {
        override val message get() =
            when (firstTurn) {
                1 -> "Turn $turn is outside 0..$lastTurn"
                else -> "Turn $turn is outside 0 and $firstTurn..$lastTurn"
            }
    }

    data class OrderDoesNotFitTurn(
        val order: List<Side>,
        val turn: Int,
    ) : PositionIssue {
        override val message get() = "Order $order is not a possible order of turn $turn"
    }

    data class SideNotInOrder(
        val side: Side,
        val order: List<Side>,
    ) : PositionIssue {
        override val message get() = "Side $side does not play in order $order"
    }

    data class PhaseNotInTurn(
        val phase: PhaseId,
        val turn: Int,
    ) : PositionIssue {
        override val message get() = "Phase $phase is not a phase of turn $turn"
    }
}

/**
 * The walk shared by the turn sequences of this package: in turn 0 each side of the order places its
 * deployment in [deploymentPhase]; from [firstTurn] to the last, each side of the order plays every phase of
 * [phases]. Turns keep the numbering of the campaign: a scenario that covers part of it starts in a later
 * [firstTurn], and the turns before it are never played. With [keepPlaying], turns go on after the last one,
 * without limit, until the game ends; without it, the campaign is over after the last turn. Subclasses say
 * which orders each turn admits and how a turn starts.
 */
abstract class PhasedTurnSequence(
    val phases: List<PhaseId>,
    val deploymentPhase: PhaseId,
    val keepPlaying: Boolean = false,
    val firstTurn: Int = 1,
) : TurnSequence {
    init {
        require(firstTurn >= 1) { "The first turn must be 1 or later" }
        require(phases.isNotEmpty()) { "A turn sequence needs at least one phase" }
        require(phases.distinct().size == phases.size) { "Phases must not repeat" }
        require(deploymentPhase !in phases) { "The deployment phase must not be one of the turn phases" }
    }

    /** Whether [order] is a possible order of [turn]. */
    protected abstract fun fits(
        turn: Int,
        order: List<Side>,
    ): Boolean

    /** The order the deployment is placed in. */
    protected abstract fun deploymentOrder(): List<Side>

    override fun first(): TurnStart {
        val order = deploymentOrder()
        return TurnStart(TurnPosition(DEPLOYMENT_TURN, order.first(), deploymentPhase), order)
    }

    override fun next(
        current: TurnPosition,
        order: List<Side>,
        lastTurn: Int,
    ): TurnStep? {
        if (check(current, order, lastTurn) != null) return null
        val sideIndex = order.indexOf(current.side)
        val nextSide = order.getOrNull(sideIndex + 1)
        if (current.turn == DEPLOYMENT_TURN) {
            return when {
                current.phase != deploymentPhase -> null
                nextSide != null -> TurnStep.Within(TurnPosition(DEPLOYMENT_TURN, nextSide, deploymentPhase))
                lastTurn >= firstTurn -> TurnStep.NewTurn(firstTurn)
                else -> null
            }
        }
        val phaseIndex = phases.indexOf(current.phase)
        return when {
            phaseIndex < 0 -> null
            phaseIndex + 1 < phases.size -> TurnStep.Within(current.copy(phase = phases[phaseIndex + 1]))
            nextSide != null -> TurnStep.Within(TurnPosition(current.turn, nextSide, phases.first()))
            current.turn < lastTurn || keepPlaying -> TurnStep.NewTurn(current.turn + 1)
            else -> TurnStep.CampaignOver
        }
    }

    override fun check(
        position: TurnPosition,
        order: List<Side>,
        lastTurn: Int,
    ): PositionIssue? {
        val turn = position.turn
        val turnPhases = phasesOf(turn)
        return when {
            turn < DEPLOYMENT_TURN || turn in 1 until firstTurn || (turn > lastTurn && !keepPlaying) ->
                PositionIssue.TurnOutOfRange(turn, lastTurn, firstTurn)
            order.distinct().size != order.size || !fits(turn, order) -> PositionIssue.OrderDoesNotFitTurn(order, turn)
            position.side !in order -> PositionIssue.SideNotInOrder(position.side, order)
            position.phase !in turnPhases -> PositionIssue.PhaseNotInTurn(position.phase, turn)
            else -> null
        }
    }

    override fun phasesOf(turn: Int): List<PhaseId> = if (turn == DEPLOYMENT_TURN) listOf(deploymentPhase) else phases

    /** First position of [turn] played in [order]. */
    protected fun startOf(
        turn: Int,
        order: List<Side>,
    ): TurnPosition = TurnPosition(turn, order.first(), phases.first())

    companion object {
        const val DEPLOYMENT_TURN = 0
    }
}

/**
 * A turn sequence with a fixed order: in turn 0, each side of [sides] places its initial deployment in
 * [deploymentPhase]; from turn 1 to the last, each side plays every phase of [phases] in turn.
 */
class FixedTurnSequence(
    val sides: List<Side>,
    phases: List<PhaseId>,
    deploymentPhase: PhaseId,
) : PhasedTurnSequence(phases, deploymentPhase) {
    init {
        require(sides.isNotEmpty()) { "A turn sequence needs at least one side" }
        require(sides.distinct().size == sides.size) { "Sides must not repeat" }
    }

    override fun fits(
        turn: Int,
        order: List<Side>,
    ): Boolean = order == sides

    override fun deploymentOrder(): List<Side> = sides

    override fun startTurn(
        turn: Int,
        previousOrder: List<Side>,
        dice: Dice,
    ): TurnStart = TurnStart(startOf(turn, sides), sides)
}

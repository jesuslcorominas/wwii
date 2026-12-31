package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.Nation
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatLog
import com.jesuslcorominas.mesademando.core.conquest.Conquest
import com.jesuslcorominas.mesademando.core.diplomacy.Diplomacy
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementLog
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementSchedule
import com.jesuslcorominas.mesademando.core.reinforcement.Reinforcements
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeOrder
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeRoll
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrder
import com.jesuslcorominas.mesademando.core.ruleset.TurnOrderRule
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.transport.Transport
import com.jesuslcorominas.mesademando.core.transport.TransportLog
import com.jesuslcorominas.mesademando.core.victory.Victory
import kotlin.reflect.KClass

/**
 * The ruleset of the game: one implementation for every preset, driven by [config]. Classic and advanced
 * are the same code with different values; each rule reads the part of [config] it needs.
 *
 * It covers the turn sequence (phases, order and initiative), who starts at war, the delayed entries,
 * the deployment and the reinforcements ([Reinforcements]), movement and transport (`Movement`,
 * [Transport]), combat ([Combat]), conquest at the end of each side's turn ([Conquest]) and victory at
 * the end of each turn ([Victory]).
 */
class StandardRuleset(
    override val config: RulesConfig,
) : Ruleset {
    override val id: RulesetId = ID

    override val turnSequence: TurnSequence =
        ScheduledTurnSequence(
            config.turnOrder,
            PHASES,
            DEPLOYMENT,
            keepPlaying = config.victory.afterLastTurn == AfterLastTurn.KEEP_PLAYING,
        )

    /**
     * The campaign sequence for a setup that starts in turn 1 with every nation; otherwise the same order of turn
     * starting in the [GameSetup.firstTurn] of the scenario and played only by the sides that have an active
     * nation on their starting side.
     */
    override fun turnSequenceFor(
        setup: GameSetup,
        catalog: NationCatalog,
    ): TurnSequence {
        if (setup.firstTurn == 1 && setup.activeNations == null) return turnSequence
        return ScheduledTurnSequence(
            config.turnOrder,
            PHASES,
            DEPLOYMENT,
            keepPlaying = config.victory.afterLastTurn == AfterLastTurn.KEEP_PLAYING,
            firstTurn = setup.firstTurn,
            sides = setup.playingSides(catalog),
        )
    }

    /** Nations with a delayed entry start out of the war; the rest, as by default. */
    override fun atWarAtStart(nation: Nation): Boolean =
        super.atWarAtStart(nation) && config.warEntry.entryOf(nation.id) == null

    /** Nations whose deployment an active special defers do not deploy at the start (see [ReinforcementSchedule]). */
    override fun deploysAtStart(
        setup: GameSetup,
        nation: NationId,
    ): Boolean = ReinforcementSchedule.deferredTurnOf(config.specials, setup, nation) == null

    /**
     * Closing [DEPLOYMENT] or [REINFORCEMENTS] runs the placement rules first ([Reinforcements]): the
     * deployment does not close while a counter can still be placed, and reinforcements not placed are lost.
     * The [COMBAT] phase does not close while a counter stopped by a zone of control still has to attack.
     * Then the rest of the turn, in [closePhase].
     */
    override fun onPhaseEnd(
        context: GameContext,
        state: GameState,
        step: TurnStep,
        dice: Dice,
    ): ActionResult {
        val placed =
            when (state.phase) {
                DEPLOYMENT -> Reinforcements.closeDeployment(context, state)
                REINFORCEMENTS -> Reinforcements.closeReinforcements(context, state)
                COMBAT ->
                    Combat.closePhase(context, state)?.let { ActionResult.Rejected(it) }
                        ?: ActionResult.Applied(state)
                else -> ActionResult.Applied(state)
            }
        if (placed !is ActionResult.Applied) return placed
        val closed = closePhase(context, placed.state, step)
        return closed.copy(events = placed.events + closed.events)
    }

    /**
     * Closing the [COMBAT] phase closes the advance after combat left open, if any.
     *
     * Closing the [END] phase closes the turn of the side: it takes the cities it holds ([Conquest]) and
     * its movement, combat and transport logs start empty for the next one. When the side is the last of
     * the turn ([step] starts a new turn or ends the campaign), the victory conditions are checked after its
     * conquest ([Victory]); if nobody won and a new turn starts, the delayed entries due by then enter the war.
     */
    private fun closePhase(
        context: GameContext,
        state: GameState,
        step: TurnStep,
    ): ActionResult.Applied {
        val closing =
            when (state.phase) {
                END -> Conquest.endOfTurn(context, state)
                COMBAT -> ActionResult.Applied(Combat.closeAdvance(state))
                else -> ActionResult.Applied(state)
            }
        val conquered = closing.state
        val closed =
            if (state.phase == END &&
                !(conquered.movement.isEmpty && conquered.combat.isEmpty && conquered.transport.isEmpty)
            ) {
                conquered.copy(movement = MovementLog(), combat = CombatLog(), transport = TransportLog())
            } else {
                conquered
            }
        val closesTurn = state.phase == END && (step is TurnStep.NewTurn || step == TurnStep.CampaignOver)
        val judged = if (closesTurn) Victory.endOfTurn(context, closed) else ActionResult.Applied(closed)
        val entered =
            if (step is TurnStep.NewTurn && !judged.state.isOver) {
                Diplomacy.startOfTurn(context, judged.state, step.turn)
            } else {
                ActionResult.Applied(judged.state)
            }
        // Victory adds no events of its own: the engine emits GameEnded.
        return entered.copy(events = closing.events + entered.events)
    }

    /** Placing in [DEPLOYMENT] and [REINFORCEMENTS], moving and transport in [MOVEMENT], combat and advance in [COMBAT]. */
    override fun actionsIn(phase: PhaseId): Set<KClass<out GameAction>> =
        when (phase) {
            DEPLOYMENT, REINFORCEMENTS -> setOf(GameAction.PlaceCounter::class)
            MOVEMENT -> setOf(GameAction.MoveCounter::class, GameAction.Embark::class, GameAction.Disembark::class)
            COMBAT -> setOf(GameAction.DeclareCombat::class, GameAction.AdvanceAfterCombat::class)
            else -> emptySet()
        }

    /** The pending deployment or the reinforcements of the active side, with the hexes [resolve] accepts. */
    override fun placements(
        context: GameContext,
        state: GameState,
    ): Map<CounterId, List<HexCoord>> = Reinforcements.options(context, state, DEPLOYMENT, REINFORCEMENTS)

    /** The attacks that stopping in a zone of control forced are not made. */
    override fun withoutObligations(state: GameState): GameState =
        state.copy(movement = state.movement.copy(mustAttack = emptyMap()))

    /** The end phase only hooks the end-of-turn effects: nobody acts in it. */
    override fun closesItself(phase: PhaseId): Boolean = phase == END

    override fun resolve(
        context: GameContext,
        state: GameState,
        action: GameAction,
        dice: Dice,
    ): ActionResult =
        when (action) {
            is GameAction.PlaceCounter -> Reinforcements.place(context, state, action, DEPLOYMENT, REINFORCEMENTS)
            is GameAction.MoveCounter -> Transport.resolveMove(context, state, action, MOVEMENT)
            is GameAction.DeclareCombat -> Combat.resolve(context, state, action, COMBAT, dice)
            is GameAction.Embark -> Transport.embark(context, state, action, MOVEMENT)
            is GameAction.Disembark -> Transport.disembark(context, state, action, MOVEMENT)
            is GameAction.AdvanceAfterCombat -> Combat.advance(context, state, action, COMBAT)
            else -> super.resolve(context, state, action, dice)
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
 * order of [firstTurn]; from [firstTurn] to the last, the sides play every phase of [phases] in the order of
 * their turn. A [TurnOrderRule.Fixed] turn always has the same order; in a [TurnOrderRule.Initiative] turn each
 * side rolls the die of the rule when the turn starts, and [InitiativeOrder] turns the rolls into the order.
 * With [keepPlaying], the turns after the last one follow the rule of the last segment.
 *
 * With [sides], only those sides play: every rule keeps its order without the others, and only they roll for
 * initiative. Null means every side of the rule.
 */
class ScheduledTurnSequence(
    val order: TurnOrder,
    phases: List<PhaseId>,
    deploymentPhase: PhaseId,
    keepPlaying: Boolean = false,
    firstTurn: Int = 1,
    val sides: Set<Side>? = null,
) : PhasedTurnSequence(phases, deploymentPhase, keepPlaying, firstTurn) {
    init {
        require(order.segments.all { playing(it.rule).isNotEmpty() }) {
            "Every rule of the turn order needs at least one of the sides that play ($sides)"
        }
    }

    /** Sides of [rule] that play, in its order. */
    private fun playing(rule: TurnOrderRule): List<Side> =
        sides?.let { s -> rule.sides.filter { it in s } } ?: rule.sides

    override fun deploymentOrder(): List<Side> = playing(order.ruleFor(firstTurn))

    override fun fits(
        turn: Int,
        order: List<Side>,
    ): Boolean {
        if (turn == DEPLOYMENT_TURN) return order == deploymentOrder()
        val rule = this.order.ruleFor(turn)
        val sides = playing(rule)
        return when (rule) {
            is TurnOrderRule.Fixed -> order == sides
            is TurnOrderRule.Initiative -> order.size == sides.size && order.toSet() == sides.toSet()
        }
    }

    override fun startTurn(
        turn: Int,
        previousOrder: List<Side>,
        dice: Dice,
    ): TurnStart =
        when (val rule = order.ruleFor(turn)) {
            is TurnOrderRule.Fixed -> playing(rule).let { TurnStart(startOf(turn, it), it) }
            is TurnOrderRule.Initiative -> {
                val rolls = playing(rule).map { InitiativeRoll(it, rule.faces[dice.roll(rule.faces.size) - 1]) }
                val played = InitiativeOrder.resolve(rolls, previousOrder, rule.tieBreak)
                TurnStart(startOf(turn, played), played, rolls)
            }
        }
}

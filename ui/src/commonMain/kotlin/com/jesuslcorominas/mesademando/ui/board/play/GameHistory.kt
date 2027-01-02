package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.MovementEvent
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.reinforcement.ReinforcementEvent
import com.jesuslcorominas.mesademando.core.transport.TransportEvent
import com.jesuslcorominas.mesademando.ui.game.hud.EventLog
import com.jesuslcorominas.mesademando.ui.game.hud.LogEntry

/** What a line of the history is about, for grouping and filtering it. */
enum class HistoryKind {
    /** A counter moved, went aboard or got off a carrier, or advanced after a combat. */
    MOVE,

    /** A combat, with its dice and its result. */
    COMBAT,

    /** A counter put on the map, or reinforcements that could not be. */
    PLACE,

    /** A city, a territory or a nation changed hands, or the game ended. */
    OWNER,

    /** A nation went to war. */
    WAR,
}

/**
 * A line of the history: something one action of the game did, with the ids of what it names. [action] is the
 * index of that action in [PlayLog.actions], which is what the map shows it with. The interface turns it into
 * text with its resources and the names of the map and the catalog.
 */
sealed interface HistoryLine {
    val action: Int
    val kind: HistoryKind

    /** [counter], of [type], went from [from] along [path]; [straits] holds the strait bridges it crossed. */
    data class Moved(
        override val action: Int,
        val counter: CounterId,
        val type: CounterType,
        val from: HexCoord,
        val path: List<HexCoord>,
        val straits: List<HexCoord> = emptyList(),
    ) : HistoryLine {
        override val kind get() = HistoryKind.MOVE
        val to: HexCoord get() = path.lastOrNull() ?: from
    }

    /** [counter] went from [from] along [path] (empty when it started next to it) aboard [carrier], of [carrierType]. */
    data class Embarked(
        override val action: Int,
        val counter: CounterId,
        val carrier: CounterId,
        val carrierType: CounterType,
        val from: HexCoord,
        val path: List<HexCoord>,
    ) : HistoryLine {
        override val kind get() = HistoryKind.MOVE
    }

    /** [counter] got off [carrier], of [carrierType], onto [hex]. */
    data class Disembarked(
        override val action: Int,
        val counter: CounterId,
        val carrier: CounterId,
        val carrierType: CounterType,
        val hex: HexCoord,
    ) : HistoryLine {
        override val kind get() = HistoryKind.MOVE
    }

    /** The winning attacker [counter] advanced from [from] into [to], emptied by the combat. */
    data class Advanced(
        override val action: Int,
        val counter: CounterId,
        val from: HexCoord,
        val to: HexCoord,
    ) : HistoryLine {
        override val kind get() = HistoryKind.MOVE
    }

    /**
     * A combat of [battle] against [targets]: the counters on each side and their nations, every round thrown, the
     * [winner] (null when it had no effect) and what it left: the counters [lost] (with the cargo that fell with
     * its carrier) and the ones that [retreated].
     */
    data class Combat(
        override val action: Int,
        val battle: BattleKind,
        val targets: List<HexCoord>,
        val attackers: List<CounterId>,
        val defenders: List<CounterId>,
        val attackerNations: List<NationId>,
        val defenderNations: List<NationId>,
        val rounds: List<CombatRound>,
        val winner: CombatWinner?,
        val lost: List<Loss> = emptyList(),
        val retreated: List<Retreat> = emptyList(),
    ) : HistoryLine {
        override val kind get() = HistoryKind.COMBAT
    }

    /** [counter] was put on [hex]. */
    data class Placed(
        override val action: Int,
        val counter: CounterId,
        val hex: HexCoord,
    ) : HistoryLine {
        override val kind get() = HistoryKind.PLACE
    }

    /** [counters] could not be placed and are lost for good. */
    data class ReinforcementsLost(
        override val action: Int,
        val counters: List<CounterId>,
    ) : HistoryLine {
        override val kind get() = HistoryKind.PLACE
    }

    /** What the game log tells: a change of hands, an entry into the war or the end of the game. */
    data class Told(
        override val action: Int,
        val entry: LogEntry,
    ) : HistoryLine {
        override val kind get() =
            if (entry is LogEntry.EnteredWar) HistoryKind.WAR else HistoryKind.OWNER
    }
}

/** A counter eliminated in [hex]; [aboard] when it fell with its carrier. */
data class Loss(
    val counter: CounterId,
    val hex: HexCoord?,
    val aboard: Boolean = false,
)

/** A counter that retreated from [from] to [to]. */
data class Retreat(
    val counter: CounterId,
    val from: HexCoord,
    val to: HexCoord,
)

/** The lines of one [phase] played by [side] in turn [turn], oldest first. */
data class HistoryBlock(
    val turn: Int,
    val side: Side,
    val phase: PhaseId,
    val lines: List<HistoryLine>,
)

/** The phases of one campaign [turn] that left lines, in the order they were played. */
data class HistoryTurn(
    val turn: Int,
    val blocks: List<HistoryBlock>,
)

/**
 * The history of a game: every line of every action, of every side, grouped by turn and by the side and phase
 * that played it, everything in the order it happened (the interface decides what goes on top). It is a function
 * of [PlayLog.initial], [PlayLog.actions] and [PlayLog.events], so a loaded game tells the same as a game just
 * played, and an undone move takes its lines out.
 *
 * Who played a block comes from the position of the game (the side whose phase it is), never from who controls
 * that side: the same history tells the turn of the AI, of another player on this device or of a player online.
 */
object GameHistory {
    fun of(log: PlayLog): List<HistoryTurn> = of(log.context, log.initial.position, log.actions, log.events)

    /** The lines of the actions of [log] in [range], oldest first, whatever block they belong to. */
    fun lines(
        log: PlayLog,
        range: IntRange,
    ): List<HistoryLine> =
        range.flatMap { linesOf(log.context, it, log.actions[it], log.events.getOrNull(it).orEmpty()) }

    internal fun of(
        context: GameContext,
        start: TurnPosition,
        actions: List<GameAction>,
        events: List<List<GameEvent>>,
    ): List<HistoryTurn> {
        val blocks = ArrayList<HistoryBlock>()
        var position = start
        var lines = ArrayList<HistoryLine>()

        fun close() {
            if (lines.isNotEmpty()) blocks += HistoryBlock(position.turn, position.side, position.phase, lines)
            lines = ArrayList()
        }

        actions.forEachIndexed { index, action ->
            // The events of an action are cut where a new phase starts: what an action that closes a phase does
            // after that (a reinforcement placed by the engine, a nation that enters the war on its date) belongs to
            // the next one.
            var segment = ArrayList<GameEvent>()
            for (event in events.getOrNull(index).orEmpty()) {
                if (event is EngineEvent.PhaseStarted) {
                    lines += linesOf(context, index, action, segment)
                    segment = ArrayList()
                    close()
                    position = event.position
                } else {
                    segment += event
                }
            }
            lines += linesOf(context, index, action, segment)
        }
        close()
        return blocks.groupBy { it.turn }.map { (turn, of) -> HistoryTurn(turn, of) }
    }

    /** The lines that [events], told by [action] (the action at [index]), give, in the order they happened. */
    private fun linesOf(
        context: GameContext,
        index: Int,
        action: GameAction,
        events: List<GameEvent>,
    ): List<HistoryLine> {
        val result = ArrayList<HistoryLine>()
        // The combat under way, completed with the eliminations and retreats that follow it.
        var combat: HistoryLine.Combat? = null

        fun closeCombat() {
            combat?.let(result::add)
            combat = null
        }

        for (event in events) {
            val open = combat
            when (event) {
                is CombatEvent.CombatResolved -> {
                    closeCombat()
                    combat =
                        HistoryLine.Combat(
                            action = index,
                            battle = event.kind,
                            targets = (action as? GameAction.DeclareCombat)?.targets.orEmpty(),
                            attackers = event.attackers,
                            defenders = event.defenders,
                            attackerNations = nationsOf(context, event.attackers),
                            defenderNations = nationsOf(context, event.defenders),
                            rounds = event.rounds,
                            winner = event.winner,
                        )
                }
                is CombatEvent.CounterEliminated ->
                    if (open != null) combat = open.copy(lost = open.lost + Loss(event.counter, event.hex))
                is TransportEvent.CargoLost ->
                    if (open != null) {
                        combat = open.copy(lost = open.lost + event.cargo.map { Loss(it, null, aboard = true) })
                    }
                is CombatEvent.CounterRetreated ->
                    if (open != null) {
                        combat = open.copy(retreated = open.retreated + Retreat(event.counter, event.from, event.to))
                    }
                is CombatEvent.StandCheck, is EngineEvent.DiceRolled -> Unit
                else -> {
                    closeCombat()
                    lineOf(context, index, action, event, events)?.let(result::add)
                }
            }
        }
        closeCombat()
        return result
    }

    private fun lineOf(
        context: GameContext,
        index: Int,
        action: GameAction,
        event: GameEvent,
        all: List<GameEvent>,
    ): HistoryLine? =
        when (event) {
            is MovementEvent.CounterMoved ->
                HistoryLine.Moved(
                    action = index,
                    counter = event.counter,
                    type = typeOf(context, event.counter),
                    from = event.from,
                    path = event.path,
                    straits =
                        all
                            .filterIsInstance<TransportEvent.StraitCrossed>()
                            .filter { it.counter == event.counter }
                            .map { it.strait },
                )
            is TransportEvent.Embarked ->
                HistoryLine.Embarked(
                    action = index,
                    counter = event.counter,
                    carrier = event.carrier,
                    carrierType = typeOf(context, event.carrier),
                    from = event.from,
                    path = event.path,
                )
            is TransportEvent.Disembarked ->
                HistoryLine.Disembarked(index, event.counter, event.carrier, typeOf(context, event.carrier), event.hex)
            is CombatEvent.CounterAdvanced -> HistoryLine.Advanced(index, event.counter, event.from, event.to)
            is ReinforcementEvent.CounterPlaced -> HistoryLine.Placed(index, event.counter, event.hex)
            is ReinforcementEvent.ReinforcementsLost -> HistoryLine.ReinforcementsLost(index, event.counters)
            // A counter eliminated or retreated outside a combat is told as the game log tells it.
            else ->
                EventLog
                    .entryOf(context, action, event)
                    ?.takeUnless { it is LogEntry.TurnBegan }
                    ?.let { HistoryLine.Told(index, it) }
        }

    private fun typeOf(
        context: GameContext,
        counter: CounterId,
    ): CounterType = context.counter(counter)?.type ?: CounterType.LAND

    private fun nationsOf(
        context: GameContext,
        counters: List<CounterId>,
    ): List<NationId> = counters.mapNotNull { context.counter(it)?.nation }.distinct()
}

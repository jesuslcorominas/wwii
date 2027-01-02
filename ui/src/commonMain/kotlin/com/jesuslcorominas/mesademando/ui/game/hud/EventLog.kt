package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.conquest.ConquestEvent
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.diplomacy.WarEntryCause
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.InitiativeRoll
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog

/**
 * A line of the game log: what happened, with the ids of what it names. The interface turns it into text
 * with its resources and the names of the map and the catalog.
 */
sealed interface LogEntry {
    /** [turn] starts and its sides play in [order]; [initiative] holds the rolls when it was rolled for. */
    data class TurnBegan(
        val turn: Int,
        val order: List<Side>,
        val initiative: List<InitiativeRoll>,
    ) : LogEntry

    /** [nation] went to war on [side]: attacked by [attackedBy], or on its date when that is null. */
    data class EnteredWar(
        val nation: NationId,
        val side: Side,
        val attackedBy: NationId?,
    ) : LogEntry

    /** The counters of [attackers] attacked the ones of [defenders] at [targets]; [winner] null is no effect. */
    data class Combat(
        val attackers: List<NationId>,
        val defenders: List<NationId>,
        val targets: List<HexCoord>,
        val winner: CombatWinner?,
    ) : LogEntry

    data class CounterLost(
        val counter: CounterId,
        val hex: HexCoord,
    ) : LogEntry

    data class CounterRetreated(
        val counter: CounterId,
        val to: HexCoord,
    ) : LogEntry

    data class CityTaken(
        val city: CityId,
        val from: NationId,
        val to: NationId,
    ) : LogEntry

    data class TerritoryConquered(
        val territory: TerritoryId,
        val nation: NationId,
    ) : LogEntry

    data class Surrendered(
        val territory: TerritoryId,
        val counters: Int,
    ) : LogEntry

    data class TerritoryLiberated(
        val territory: TerritoryId,
        val nation: NationId,
    ) : LogEntry

    data class NationConquered(
        val nation: NationId,
    ) : LogEntry

    data class NationLiberated(
        val nation: NationId,
    ) : LogEntry

    data class GameOver(
        val result: GameResult,
    ) : LogEntry
}

/** The lines of one turn, most recent first. */
data class LogTurn(
    val turn: Int,
    val entries: List<LogEntry>,
)

/**
 * The game log: every event of the game the log tells, of every side, grouped by turn, most recent turn and
 * line first. It is a function of [PlayLog.events], so a loaded game shows its whole log and an undone move
 * takes its lines out. Events it has no line for (phases, dice, moves) are left out.
 */
object EventLog {
    fun of(log: PlayLog): List<LogTurn> {
        val turns = ArrayList<LogTurn>()
        var turn = log.initial.turn
        var lines = ArrayList<LogEntry>()

        fun close() {
            if (lines.isNotEmpty()) turns += LogTurn(turn, lines.asReversed().toList())
            lines = ArrayList()
        }

        log.actions.forEachIndexed { index, action ->
            for (event in log.events.getOrNull(index).orEmpty()) {
                if (event is EngineEvent.TurnStarted) {
                    close()
                    turn = event.turn
                }
                entryOf(log.context, action, event)?.let(lines::add)
            }
        }
        close()
        return turns.asReversed()
    }

    /**
     * The cities the winners of the game of [log] took in its last turn and still hold, in the order they fell;
     * none when the game has no winner. A loaded game replays its events, so it tells the same.
     */
    fun takenLastTurn(log: PlayLog): List<CityId> = takenLastTurn(log.events, log.state)

    internal fun takenLastTurn(
        events: List<List<GameEvent>>,
        state: GameState,
    ): List<CityId> {
        val winners = (state.result as? GameResult.Won)?.sides ?: return emptyList()
        return events
            .flatten()
            .takeLastWhile { it !is EngineEvent.TurnStarted }
            .filterIsInstance<ConquestEvent.CityCaptured>()
            .filter { state.sideOfOrNull(it.to) in winners && state.controllerOf(it.city) in winners }
            .map { it.city }
            .distinct()
    }

    /** The lines of the actions of [log] in [range], oldest first, without the starts of turn. */
    internal fun entries(
        log: PlayLog,
        range: IntRange,
    ): List<LogEntry> =
        range.flatMap { index ->
            val action = log.actions[index]
            log.events.getOrNull(index).orEmpty().mapNotNull { event ->
                entryOf(log.context, action, event)?.takeUnless { it is LogEntry.TurnBegan }
            }
        }

    /** The line [event], told by [action], gives in the game log; null for the events it has no line for. */
    internal fun entryOf(
        context: GameContext,
        action: GameAction,
        event: GameEvent,
    ): LogEntry? =
        when (event) {
            is EngineEvent.TurnStarted -> LogEntry.TurnBegan(event.turn, event.order, event.initiative)
            is EngineEvent.GameEnded -> LogEntry.GameOver(event.result)
            is DiplomacyEvent.NationEnteredWar ->
                LogEntry.EnteredWar(event.nation, event.side, (event.cause as? WarEntryCause.Attacked)?.aggressor)
            is CombatEvent.CombatResolved ->
                LogEntry.Combat(
                    attackers = nationsOf(context, event.attackers),
                    defenders = nationsOf(context, event.defenders),
                    targets = (action as? GameAction.DeclareCombat)?.targets.orEmpty(),
                    winner = event.winner,
                )
            is CombatEvent.CounterEliminated -> LogEntry.CounterLost(event.counter, event.hex)
            is CombatEvent.CounterRetreated -> LogEntry.CounterRetreated(event.counter, event.to)
            is ConquestEvent.CityCaptured -> LogEntry.CityTaken(event.city, event.from, event.to)
            is ConquestEvent.TerritoryConquered -> LogEntry.TerritoryConquered(event.territory, event.nation)
            is ConquestEvent.CountersSurrendered -> LogEntry.Surrendered(event.territory, event.counters.size)
            is ConquestEvent.TerritoryLiberated -> LogEntry.TerritoryLiberated(event.territory, event.nation)
            is ConquestEvent.NationConquered -> LogEntry.NationConquered(event.nation)
            is ConquestEvent.NationLiberated -> LogEntry.NationLiberated(event.nation)
            else -> null
        }

    private fun nationsOf(
        context: GameContext,
        counters: List<CounterId>,
    ): List<NationId> = counters.mapNotNull { context.counter(it)?.nation }.distinct()
}

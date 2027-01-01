package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.Battle
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.combat.Fighter
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.BoardHighlights
import com.jesuslcorominas.mesademando.ui.board.CounterMark
import com.jesuslcorominas.mesademando.ui.board.MovePreview

/**
 * What the board and the panel show in the combat phase, built once per game state and selection: the
 * highlighted hexes, the advance proposed (arrow and ghost) and the [panel]. Every figure comes from the
 * engine: the odds of [Combat.preview], the fighters of its [Battle] and the events of the combat played.
 */
data class CombatView(
    val highlights: BoardHighlights,
    val preview: MovePreview?,
    val panel: CombatPanelModel,
) {
    companion object {
        fun of(
            context: GameContext,
            state: GameState,
            selection: CombatSelection,
        ): CombatView {
            val obligations = Obligation.of(context, state)
            val panel = CombatPanelModel.of(context, state, selection, obligations)
            val shown = (selection as? CombatSelection.ConfirmWar)?.back ?: selection
            return when (shown) {
                is CombatSelection.Declaring -> {
                    val targets = CombatOptions.targets(context, state)
                    // The open targets of the obliged counters that attack, not chosen yet: where they may still meet it.
                    val owed =
                        obligations
                            .filter { it.counter in shown.attackers }
                            .flatMapTo(HashSet()) { it.targets } - shown.targets.toSet()
                    CombatView(
                        BoardHighlights(
                            reach = targets - shown.targets.toSet() - owed,
                            zoneOfControl = owed,
                            attacked = attacked(context, state, shown),
                            selected = shown.attackers.mapNotNullTo(HashSet()) { state.hexOf(it) },
                        ),
                        null,
                        panel,
                    )
                }
                is CombatSelection.Advancing -> {
                    val open = state.combat.pendingAdvance
                    val from = state.hexOf(shown.counter)
                    CombatView(
                        BoardHighlights(
                            reach = open?.hexes?.toSet().orEmpty(),
                            selected = open?.counters?.mapNotNullTo(HashSet()) { state.hexOf(it) }.orEmpty(),
                        ),
                        from?.let { MovePreview(listOf(it, shown.hex), markOf(context, state, shown.counter)) },
                        panel,
                    )
                }
                is CombatSelection.Rolling -> played(context, state, shown.result.battle, panel)
                is CombatSelection.Result -> played(context, state, shown.result.battle, panel)
                else -> {
                    // The open targets of the obliged counters, with the dashed border of a zone of control, and
                    // not under the solid one of the other targets, which would hide the dashes.
                    val owed = obligations.flatMapTo(HashSet()) { it.targets }
                    CombatView(
                        BoardHighlights(reach = CombatOptions.targets(context, state) - owed, zoneOfControl = owed),
                        null,
                        panel,
                    )
                }
            }
        }

        /** The combat played: the defenders' hexes as they were, tinted with their side, and the attackers'. */
        private fun played(
            context: GameContext,
            state: GameState,
            battle: Battle,
            panel: CombatPanelModel,
        ): CombatView {
            val attacked =
                battle.defenders
                    .mapNotNull { fighter ->
                        val side =
                            context.counter(fighter.id)?.nation?.let(state::sideOfOrNull) ?: return@mapNotNull null
                        fighter.hex to side
                    }.toMap()
            return CombatView(
                BoardHighlights(attacked = attacked, selected = battle.attackers.mapTo(HashSet()) { it.hex }),
                null,
                panel,
            )
        }

        /** Each target with the side that defends it: after the aggression the preview brings, if any. */
        private fun attacked(
            context: GameContext,
            state: GameState,
            declaring: CombatSelection.Declaring,
        ): Map<HexCoord, Side> {
            val entering =
                declaring.legal
                    ?.events
                    ?.filterIsInstance<DiplomacyEvent.NationEnteredWar>()
                    ?.associate { it.nation to it.side }
                    .orEmpty()
            return declaring.targets
                .mapNotNull { hex ->
                    val nation = state.countersAt(hex).firstNotNullOfOrNull { context.counter(it)?.nation }
                    val side = nation?.let { entering[it] ?: state.sideOfOrNull(it) } ?: return@mapNotNull null
                    hex to side
                }.toMap()
        }

        private fun markOf(
            context: GameContext,
            state: GameState,
            counter: CounterId,
        ): CounterMark? {
            val data = context.counter(counter) ?: return null
            val side = state.sideOfOrNull(data.nation) ?: return null
            return CounterMark(data.nation, side, data.type)
        }
    }
}

/** The panel of the combat phase as data, so that what it shows can be checked against the engine. */
data class CombatPanelModel(
    /** The zone of control obligations still open, in the engine's order. */
    val obligations: List<Obligation>,
    val stage: Stage,
) {
    sealed interface Stage {
        /** Nothing chosen: the panel says how to start. */
        data object Idle : Stage

        /**
         * A combat being put together: the [attackers] and [defenders] as the engine sees them ([kind],
         * factors and bonuses), and either its [odds] or why it is not legal ([rejection]).
         */
        data class Declaring(
            val kind: BattleKind?,
            val attackers: List<Fighter>,
            val defenders: List<Fighter>,
            val odds: Odds?,
            val rejection: Rejection?,
            val attackerCount: Int,
            val targetCount: Int,
        ) : Stage

        /**
         * The dice are rolling: the faces of the system to cycle through, and the faces the engine threw in
         * the first round, attackers then defenders, where they stop.
         */
        data class Rolling(
            val faces: List<Int>,
            val outcome: Outcome,
        ) : Stage {
            val finalFaces: List<Int>
                get() =
                    outcome.rounds
                        .firstOrNull()
                        ?.let { it.attackerFaces + it.defenderFaces }
                        .orEmpty()
        }

        /** The combat played. */
        data class Played(
            val outcome: Outcome,
        ) : Stage

        /** An advance proposed: [counter] into [hex]; [others] is how many more could advance instead. */
        data class Advancing(
            val counter: CounterId,
            val hex: HexCoord,
            val others: Int,
        ) : Stage
    }

    /**
     * The odds of a combat as fractions of 1, straight from `CombatOdds`: [win] is the attacker winning,
     * [noEffect] a tie that changes nothing and [lose] the defender winning; the expected counters lost by
     * each side.
     */
    data class Odds(
        val win: Double,
        val noEffect: Double,
        val lose: Double,
        val expectedAttackerLosses: Double,
        val expectedDefenderLosses: Double,
    )

    /**
     * A friendly counter a retreat went through and that threw a die to hold its hex ([CombatEvent.StandCheck]):
     * the [face], whether it [held], and what became of it when not ([fate]: null only if the engine told
     * nothing more of it).
     */
    data class StandCheck(
        val counter: CounterId,
        val face: Int,
        val held: Boolean,
        val fate: Fate?,
    ) {
        enum class Fate { RETREATED, ELIMINATED }
    }

    /**
     * What a combat gave, from its events: each round of dice (faces and totals of both sides), the
     * [winner] (null: no effect), the faces of the elimination rolls, the counters of each side
     * eliminated or retreated, and the [standChecks] of the friendly counters a retreat went through, if the
     * ruleset asks for them: only of counters outside the combat, as one of the combat is told once, as such.
     */
    data class Outcome(
        val kind: BattleKind,
        val attackers: List<Fighter>,
        val defenders: List<Fighter>,
        val rounds: List<CombatRound>,
        val winner: CombatWinner?,
        val casualtyRolls: List<Int>,
        val attackersEliminated: List<CounterId>,
        val defendersEliminated: List<CounterId>,
        val attackersRetreated: List<CounterId>,
        val defendersRetreated: List<CounterId>,
        val standChecks: List<StandCheck> = emptyList(),
    ) {
        /** Whether nobody fell or moved: no eliminated, retreated, or friendly counter that did not hold. */
        val noLosses: Boolean
            get() =
                attackersEliminated.isEmpty() &&
                    defendersEliminated.isEmpty() &&
                    attackersRetreated.isEmpty() &&
                    defendersRetreated.isEmpty() &&
                    standChecks.all { it.held }

        companion object {
            fun of(result: CombatResult): Outcome {
                val battle = result.battle
                val resolved = result.events.filterIsInstance<CombatEvent.CombatResolved>().firstOrNull()
                val attackers = battle.attackers.map { it.id }.toSet()
                val defenders = battle.defenders.map { it.id }.toSet()
                val eliminated = result.events.filterIsInstance<CombatEvent.CounterEliminated>().map { it.counter }
                // A loser that retreated through a failed stand check and then had no way out of its own retreat
                // ends eliminated: it is told once, as such.
                val retreated =
                    result.events
                        .filterIsInstance<CombatEvent.CounterRetreated>()
                        .map { it.counter }
                        .filterNot { it in eliminated }
                return Outcome(
                    kind = battle.kind,
                    attackers = battle.attackers,
                    defenders = battle.defenders,
                    rounds = resolved?.rounds.orEmpty(),
                    winner = resolved?.winner,
                    casualtyRolls = resolved?.casualtyRolls.orEmpty(),
                    attackersEliminated = eliminated.filter { it in attackers },
                    defendersEliminated = eliminated.filter { it in defenders },
                    attackersRetreated = retreated.filter { it in attackers }.distinct(),
                    defendersRetreated = retreated.filter { it in defenders }.distinct(),
                    // A loser can retreat through the hex of another loser, which then throws to hold it: that one
                    // is already told as a loser (retreated or eliminated), so it is not told twice.
                    standChecks =
                        standChecks(result.events).filterNot { it.counter in attackers || it.counter in defenders },
                )
            }

            /** Each stand check, with the retreat or elimination that the engine told right after a failed one. */
            private fun standChecks(events: List<GameEvent>): List<StandCheck> =
                events.mapIndexedNotNull { index, event ->
                    if (event !is CombatEvent.StandCheck) return@mapIndexedNotNull null
                    val fate =
                        if (event.held) {
                            null
                        } else {
                            events.drop(index + 1).firstNotNullOfOrNull { after ->
                                when {
                                    after is CombatEvent.CounterRetreated && after.counter == event.counter ->
                                        StandCheck.Fate.RETREATED
                                    after is CombatEvent.CounterEliminated && after.counter == event.counter ->
                                        StandCheck.Fate.ELIMINATED
                                    else -> null
                                }
                            }
                        }
                    StandCheck(event.counter, event.face, event.held, fate)
                }
        }
    }

    companion object {
        fun of(
            context: GameContext,
            state: GameState,
            selection: CombatSelection,
            obligations: List<Obligation>,
        ): CombatPanelModel {
            val shown = (selection as? CombatSelection.ConfirmWar)?.back ?: selection
            val stage =
                when (shown) {
                    is CombatSelection.Declaring ->
                        when (val preview = shown.preview) {
                            is CombatPreview.Legal ->
                                Stage.Declaring(
                                    kind = preview.battle.kind,
                                    attackers = preview.battle.attackers,
                                    defenders = preview.battle.defenders,
                                    odds =
                                        Odds(
                                            win = preview.odds.attackerWins,
                                            noEffect = preview.odds.noEffect,
                                            lose = preview.odds.defenderWins,
                                            expectedAttackerLosses = preview.odds.expectedAttackerLosses,
                                            expectedDefenderLosses = preview.odds.expectedDefenderLosses,
                                        ),
                                    rejection = null,
                                    attackerCount = shown.attackers.size,
                                    targetCount = shown.targets.size,
                                )
                            is CombatPreview.Illegal ->
                                Stage.Declaring(
                                    kind = null,
                                    attackers = emptyList(),
                                    defenders = emptyList(),
                                    odds = null,
                                    rejection = preview.reason,
                                    attackerCount = shown.attackers.size,
                                    targetCount = shown.targets.size,
                                )
                        }
                    is CombatSelection.Rolling ->
                        Stage.Rolling(context.ruleset.config.combat.system.faces, Outcome.of(shown.result))
                    is CombatSelection.Result -> Stage.Played(Outcome.of(shown.result))
                    is CombatSelection.Advancing ->
                        Stage.Advancing(
                            shown.counter,
                            shown.hex,
                            (
                                state.combat.pendingAdvance
                                    ?.counters
                                    ?.size ?: 1
                            ) - 1,
                        )
                    else -> Stage.Idle
                }
            return CombatPanelModel(obligations, stage)
        }
    }
}

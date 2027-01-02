package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.PlayerSeats
import com.jesuslcorominas.mesademando.core.nation.Side

/** What one side did in a stretch of the game, counted. */
data class SideTally(
    val side: Side,
    /** Different counters that moved, went aboard or got off a carrier. */
    val moved: Int = 0,
    val placed: Int = 0,
    /** Combats the side declared, and how many of those it won. */
    val combats: Int = 0,
    val won: Int = 0,
    /** Counters of the side lost in its combats, and of the enemy eliminated in them. */
    val lost: Int = 0,
    val eliminated: Int = 0,
)

/**
 * What the sides that do not play here did since one of the sides that do played last: the range of its actions
 * in [PlayLog.actions] ([range]), a tally per side that played, in the order they played, and the lines that
 * changed hands or brought a nation into the war ([changes]), oldest first.
 *
 * It only knows which sides play here: the others may be the AI, another player on this device or a player
 * online, and it tells them the same.
 */
data class OtherTurn(
    val range: IntRange,
    val sides: List<SideTally>,
    val changes: List<HistoryLine>,
) {
    companion object {
        /**
         * The turn of the others in [log] as seen by [local], from its [history] ([GameHistory.of] of the same log):
         * the last stretch of actions of other sides; null when only [local] has played.
         */
        fun of(
            log: PlayLog,
            history: List<HistoryTurn>,
            local: Set<Side>,
        ): OtherTurn? = of(log.actions, history, local)

        /**
         * The turn of the others for whoever has the control in [log] now: null unless the active side is one of
         * [people], the sides played by the people on this device. The own sides are those of the player of the
         * active side in [seats], all of them: a person who plays two sides does not see one as another's. So with
         * several people on one device each one sees what everybody else did since its last turn, the other people
         * included.
         */
        fun forActive(
            log: PlayLog,
            history: List<HistoryTurn>,
            seats: PlayerSeats,
            people: Set<Side>,
        ): OtherTurn? = forActive(log.state.activeSide, log.actions, history, seats, people)

        /** [forActive] for the [active] side, the [actions] of a game and its [history]. */
        internal fun forActive(
            active: Side,
            actions: List<GameAction>,
            history: List<HistoryTurn>,
            seats: PlayerSeats,
            people: Set<Side>,
        ): OtherTurn? {
            if (active !in people) return null
            return of(actions, history, ownSides(active, seats))
        }

        /** The sides of the player of [active] in [seats], all of them: the ones [forActive] looks from. */
        fun ownSides(
            active: Side,
            seats: PlayerSeats,
        ): Set<Side> = seats.playerOf(active)?.let(seats::sidesOf) ?: setOf(active)

        /** [of] for the [actions] of a game and its [history]. */
        internal fun of(
            actions: List<GameAction>,
            history: List<HistoryTurn>,
            local: Set<Side>,
        ): OtherTurn? {
            // The turn of the others ends with the last action of a side that does not play here, and starts after
            // the last action of one that does before it: the local side may have played since (its reinforcements
            // come before its first look at the board) and the turn of the others is still the one it has not seen.
            val lastOther = actions.indexOfLast { it.side !in local }
            if (lastOther < 0) return null
            val last = actions.subList(0, lastOther).indexOfLast { it.side in local }
            // What the last action of a local side told after it closed its phase belongs to the next one: the
            // blocks of the others are taken from that action on.
            val from = last.coerceAtLeast(0)
            val blocks =
                history
                    .flatMap { it.blocks }
                    .filter { it.side !in local }
                    .map { block -> block to block.lines.filter { it.action in from..lastOther } }
                    .filter { (_, lines) -> lines.isNotEmpty() }
            if (blocks.isEmpty()) return null
            val tallies = LinkedHashMap<Side, SideTally>()
            for ((block, lines) in blocks) {
                val previous = tallies[block.side] ?: SideTally(block.side)
                tallies[block.side] = previous + tally(block.side, lines)
            }
            val changes = blocks.flatMap { (_, lines) -> lines.filterIsInstance<HistoryLine.Told>() }
            return OtherTurn((last + 1)..lastOther, tallies.values.toList(), changes)
        }

        /** What [side] did in [lines]. */
        fun tally(
            side: Side,
            lines: List<HistoryLine>,
        ): SideTally {
            val combats = lines.filterIsInstance<HistoryLine.Combat>()
            return SideTally(
                side = side,
                moved = movedCounters(lines).size,
                placed = lines.count { it is HistoryLine.Placed },
                combats = combats.size,
                won = combats.count { it.winner == CombatWinner.ATTACKER },
                lost = combats.sumOf { combat -> combat.lost.count { it.counter in combat.attackers } },
                eliminated = combats.sumOf { combat -> combat.lost.count { it.counter !in combat.attackers } },
            )
        }

        /** The different counters that moved in [lines]: by land, sea or air, going aboard or getting off. */
        fun movedCounters(lines: List<HistoryLine>): Set<CounterId> =
            lines
                .mapNotNull {
                    when (it) {
                        is HistoryLine.Moved -> it.counter
                        is HistoryLine.Embarked -> it.counter
                        is HistoryLine.Disembarked -> it.counter
                        else -> null
                    }
                }.toSet()

        private operator fun SideTally.plus(other: SideTally) =
            copy(
                moved = moved + other.moved,
                placed = placed + other.placed,
                combats = combats + other.combats,
                won = won + other.won,
                lost = lost + other.lost,
                eliminated = eliminated + other.eliminated,
            )
    }
}

package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.Counter
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.HexDirections
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.movement.DiplomaticBelligerence
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome

/**
 * The retreat of the losers of a combat ([LoserOutcome.Retreat]). Each loser still on the board, in the
 * declared order, moves away from the hexes of the other side of the combat; it sees the board as the
 * previous ones left it.
 *
 * - **Away.** Each neighbour scores the sum of its squared euclidean distances (cube coordinates, so
 *   integer) to those hexes: the neighbour straight opposite a single attacker beats the two rear
 *   sides, which the hex distance would tie with it.
 * - **Where it may go.** A hex of its terrain (land, sea, anything but a lake for aircraft), with no
 *   counter of another side and in a territory it enters without a new aggression: its own, an allied
 *   one or one of a nation it is already at war with. A retreat never brings anybody into the war, and
 *   a zone of control neither stops it nor obliges it to attack.
 * - **Which one.** The empty neighbour with the highest score; ties go to one out of an enemy zone of
 *   control, then to the lowest direction of [HexDirections]. With no empty neighbour, straight along
 *   the best direction whose first hex holds friendly counters, through them, up to the first empty
 *   hex; if a direction does not get there, the next one. With no way out, the loser is eliminated.
 * - **Stand checks.** With `friendlyStandCheck`, each friendly counter the retreat went through, in the
 *   order of the path, throws the die of the combat system: a face up to its combat factor holds;
 *   otherwise it retreats too along the same direction, through friendly counters without new checks,
 *   or is eliminated if it gets nowhere. Every die is thrown in that fixed order, after the combat's.
 */
internal object Retreat {
    /** Removes a counter from the game: `Combat`'s single elimination point. */
    fun interface Eliminate {
        fun apply(
            state: GameState,
            counter: CounterId,
            hex: HexCoord,
        ): ActionResult.Applied
    }

    fun apply(
        context: GameContext,
        state: GameState,
        losers: List<CounterId>,
        threats: List<HexCoord>,
        rule: LoserOutcome.Retreat,
        source: FaceSource,
        eliminate: Eliminate,
    ): ActionResult.Applied {
        var current = state
        val events = mutableListOf<GameEvent>()
        for (loser in losers) {
            val from = (current.locationOf(loser) as? CounterLocation.OnMap)?.hex ?: continue
            val counter = context.counter(loser) ?: continue
            val route = Ground(context, current, counter).route(from, threats)
            if (route == null) {
                val eliminated = eliminate.apply(current, loser, from)
                current = eliminated.state
                events += eliminated.events
                continue
            }
            current = current.withCounter(loser, CounterLocation.OnMap(route.to))
            events += CombatEvent.CounterRetreated(loser, from, route.to)
            if (!rule.friendlyStandCheck) continue
            for (passed in route.through) {
                val checked = standCheck(context, current, passed, route.direction, source, eliminate)
                current = checked.state
                events += checked.events
            }
        }
        return ActionResult.Applied(current, events)
    }

    /** The stand check of [passed], and its own retreat along [direction] if it fails. */
    private fun standCheck(
        context: GameContext,
        state: GameState,
        passed: CounterId,
        direction: Int,
        source: FaceSource,
        eliminate: Eliminate,
    ): ActionResult.Applied {
        val counter = context.counter(passed) ?: return ActionResult.Applied(state)
        val at = (state.locationOf(passed) as? CounterLocation.OnMap)?.hex ?: return ActionResult.Applied(state)
        val combat = context.ruleset.config.combat
        val face = source.roll(combat.system.faces)
        val held = face <= combat.factorOf(counter.type)
        val check = CombatEvent.StandCheck(passed, face, held)
        if (held) return ActionResult.Applied(state, listOf(check))
        val route =
            Ground(context, state, counter).straight(at, direction)
                ?: return eliminate.apply(state, passed, at).let { it.copy(events = listOf(check) + it.events) }
        return ActionResult.Applied(
            state.withCounter(passed, CounterLocation.OnMap(route.to)),
            listOf(check, CombatEvent.CounterRetreated(passed, at, route.to)),
        )
    }

    /** Where a retreat ends: [to], reached along [direction] through the friendly counters [through]. */
    private class Route(
        val to: HexCoord,
        val direction: Int,
        val through: List<CounterId>,
    )

    /** The board as [counter] sees it when it retreats. */
    private class Ground(
        private val context: GameContext,
        private val state: GameState,
        private val counter: Counter,
    ) {
        private val nation: NationId = counter.nation
        private val side = state.sideOfOrNull(nation)

        fun route(
            from: HexCoord,
            threats: List<HexCoord>,
        ): Route? {
            val ranked =
                (0 until HexDirections.COUNT)
                    .map { it to from.neighbor(it) }
                    .filter { (_, hex) -> fits(hex) && onlyFriends(hex) }
                    .sortedWith(
                        compareByDescending<Pair<Int, HexCoord>> { (_, hex) -> score(hex, threats) }
                            .thenBy { (_, hex) -> inEnemyZone(hex) }
                            .thenBy { (direction, _) -> direction },
                    )
            ranked
                .firstOrNull { (_, hex) -> state.countersAt(hex).isEmpty() }
                ?.let { (direction, hex) -> return Route(hex, direction, emptyList()) }
            return ranked.firstNotNullOfOrNull { (direction, _) -> straight(from, direction) }
        }

        /** Straight from [from] along [direction] through friendly counters up to the first empty hex, or null. */
        fun straight(
            from: HexCoord,
            direction: Int,
        ): Route? {
            val through = mutableListOf<CounterId>()
            var hex = from.neighbor(direction)
            while (fits(hex) && onlyFriends(hex)) {
                val here = state.countersAt(hex)
                if (here.isEmpty()) return Route(hex, direction, through)
                through += here.sortedBy { it.value }
                hex = hex.neighbor(direction)
            }
            return null
        }

        /** On the board, of its terrain and in a territory it enters without a new aggression. */
        private fun fits(hex: HexCoord): Boolean {
            val terrain = context.map.hex(hex)?.terrain ?: return false
            val fitsTerrain =
                when (counter.type) {
                    CounterType.LAND -> terrain == Terrain.LAND
                    CounterType.NAVAL -> terrain == Terrain.SEA
                    CounterType.AIR -> terrain != Terrain.LAKE
                }
            if (!fitsTerrain) return false
            val owner = context.map.territoryAt(hex)?.nation ?: return true
            if (owner == nation) return true
            val ownerSide = state.sideOfOrNull(owner) ?: return false
            return (side != null && side.isAlliedWith(ownerSide)) ||
                DiplomaticBelligerence.areEnemies(state, nation, owner)
        }

        /**
         * No counter of another side: enemies, neutrals and the allied side all block. Neutrals are friends of
         * nobody, so a neutral counter only passes through counters of its own nation; a counter whose nation is
         * not in the game has no friends at all. With validated data the engine never retreats a neutral or a
         * counter of a nation out of the game (a neutral attacked enters the war first), so both are guards only.
         */
        private fun onlyFriends(hex: HexCoord): Boolean {
            val own = side ?: return state.countersAt(hex).isEmpty()
            return state.countersAt(hex).all { id ->
                val other = context.counter(id)?.nation ?: return@all false
                if (own == Side.NEUTRAL) other == nation else state.sideOfOrNull(other) == own
            }
        }

        private fun score(
            hex: HexCoord,
            threats: List<HexCoord>,
        ): Int =
            threats.sumOf {
                val d = hex - it
                d.q * d.q + d.r * d.r + d.s * d.s
            }

        /** Next to an enemy surface counter. Aircraft ignore zones of control. */
        private fun inEnemyZone(hex: HexCoord): Boolean =
            counter.type != CounterType.AIR &&
                hex.neighbors().any { near ->
                    state.countersAt(near).any { id ->
                        val other = context.counter(id)
                        other != null &&
                            other.type != CounterType.AIR &&
                            DiplomaticBelligerence.areEnemies(state, nation, other.nation)
                    }
                }
    }
}

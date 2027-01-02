package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.Counter
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.diplomacy.Diplomacy
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.nation.isAlliedWith
import com.jesuslcorominas.mesademando.core.ruleset.MultipleZonesRule

/**
 * Turns a `DeclareCombat` into a [Battle]: every check of the rules happens here, before any die is
 * thrown, so a rejected combat never touches the generator. Reads `combat`, `mountain.defense` and the
 * zone of control obligations of `GameState.movement`, and goes through [Diplomacy.aggression] for each
 * pair of attacking and defending nations.
 */
internal object BattleSetup {
    sealed interface Result {
        data class Illegal(
            val reason: Rejection,
        ) : Result

        /** A legal combat: [state] and [events] already carry the aggression, if any. */
        data class Ready(
            val state: GameState,
            val events: List<GameEvent>,
            val battle: Battle,
            val resolver: CombatResolver,
        ) : Result
    }

    private class Placed(
        val counter: Counter,
        val hex: HexCoord,
    ) {
        val id: CounterId get() = counter.id
        val isAir: Boolean get() = counter.type == CounterType.AIR
    }

    /**
     * The combat [action] declares, or why it is illegal. With [obligations] false it leaves out the zone of
     * control obligations, which is how [addable] and [canFight] ask whether a combat is possible at all.
     */
    fun declare(
        context: GameContext,
        state: GameState,
        action: GameAction.DeclareCombat,
        obligations: Boolean = true,
    ): Result {
        actionIssue(context, state, action)?.let { return Result.Illegal(it) }
        val resolver = CombatResolvers.of(context.ruleset.config.combat)
        val attackers = mutableListOf<Placed>()
        for (id in action.attackers) {
            attackers += placed(context, state, id) { return it }
        }
        val defenders = mutableListOf<Placed>()
        for (hex in action.targets) {
            val here = state.countersAt(hex)
            if (here.isEmpty()) return Result.Illegal(CombatRejection.EmptyTarget(hex))
            for (id in here) defenders += placed(context, state, id) { return it }
        }
        val kind = kindOf(attackers, defenders) ?: return Result.Illegal(CombatRejection.MixedTypes)
        val battle = battle(context, kind, attackers, defenders)
        resolver.participationIssue(battle)?.let { return Result.Illegal(it) }
        if (kind == BattleKind.COMBINED && !context.ruleset.config.combat.combinedAttack.allowedAgainstMountain) {
            defenders
                .firstOrNull { !it.isAir && inMountain(context, it.hex) }
                ?.let { return Result.Illegal(CombatRejection.CombinedAgainstMountain(it.hex)) }
        }
        if (obligations) obligationIssue(context, state, action)?.let { return Result.Illegal(it) }
        return aggression(context, state, attackers, defenders, battle, resolver)
    }

    /**
     * The shape of the action, the same checks the engine makes before calling the ruleset: targets and
     * attackers not empty, targets on the map and not repeated, attackers not repeated and of the acting
     * side. Repeated here so that [Combat.preview], which the engine does not guard, never builds a combat
     * from a malformed action.
     */
    private fun actionIssue(
        context: GameContext,
        state: GameState,
        action: GameAction.DeclareCombat,
    ): Rejection? {
        if (action.targets.isEmpty()) return EngineRejection.NoTargets
        action.targets.firstOrNull { it !in context.map }?.let { return EngineRejection.HexNotOnMap(it) }
        firstRepeated(action.targets)?.let { return EngineRejection.RepeatedHex(it) }
        if (action.attackers.isEmpty()) return EngineRejection.NoAttackers
        firstRepeated(action.attackers)?.let { return EngineRejection.RepeatedCounter(it) }
        for (id in action.attackers) {
            val counter = context.counter(id)
            if (counter == null || id !in state.counters) return EngineRejection.UnknownCounter(id)
            if (state.sideOfOrNull(counter.nation) != action.side) return EngineRejection.NotOwnCounter(id, action.side)
        }
        return null
    }

    private fun <T> firstRepeated(items: List<T>): T? {
        val seen = HashSet<T>()
        return items.firstOrNull { !seen.add(it) }
    }

    /** The open targets of [counter]: hexes of [targets] that still hold an enemy that has not fought this turn. */
    fun openTargets(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        targets: List<HexCoord>,
    ): List<HexCoord> {
        val nation = context.counter(counter)?.nation ?: return emptyList()
        return targets.filter { enemySideIn(context, state, nation, it) != null }
    }

    private inline fun placed(
        context: GameContext,
        state: GameState,
        id: CounterId,
        illegal: (Result.Illegal) -> Nothing,
    ): Placed {
        val counter = context.counter(id) ?: illegal(Result.Illegal(EngineRejection.UnknownCounter(id)))
        val location =
            state.locationOf(id) as? CounterLocation.OnMap ?: illegal(Result.Illegal(CombatRejection.NotOnMap(id)))
        if (state.combat.hasFought(id)) illegal(Result.Illegal(CombatRejection.AlreadyFought(id)))
        return Placed(counter, location.hex)
    }

    /** Surface against surface, air against air, or one of each against a single counter. */
    private fun kindOf(
        attackers: List<Placed>,
        defenders: List<Placed>,
    ): BattleKind? {
        val airAttackers = attackers.count { it.isAir }
        val airDefenders = defenders.count { it.isAir }
        return when {
            airAttackers == 0 && airDefenders == 0 -> BattleKind.SURFACE
            airAttackers == attackers.size && airDefenders == defenders.size -> BattleKind.AIR
            airAttackers == 1 && attackers.size == 2 && defenders.size == 1 -> BattleKind.COMBINED
            else -> null
        }
    }

    private fun battle(
        context: GameContext,
        kind: BattleKind,
        attackers: List<Placed>,
        defenders: List<Placed>,
    ): Battle {
        val combat = context.ruleset.config.combat
        val combined = combat.combinedAttack
        // The pair of a combined attack fights with its fixed factor instead of its own.
        val pair =
            if (kind == BattleKind.COMBINED) listOf(CombatModifier.Combined(combined.attackerFactor)) else emptyList()
        val attacking =
            attackers.map {
                val type = it.counter.type
                Fighter.of(it.id, type, it.hex, combat.factorOf(type), pair)
            }
        val defending =
            defenders.map {
                val type = it.counter.type
                val fixed =
                    when {
                        kind != BattleKind.COMBINED -> null
                        type == CounterType.NAVAL -> combined.navalDefenderFactor
                        else -> combined.defenderFactor
                    }
                defender(context, it, fixed, attackers)
            }
        return Battle(kind, attacking, defending)
    }

    /**
     * A defender with what changes it: the [fixed] factor of a combined attack, and the mountain and river of
     * its hex, which do not affect aircraft.
     */
    private fun defender(
        context: GameContext,
        placed: Placed,
        fixed: Int?,
        attackers: List<Placed>,
    ): Fighter {
        val config = context.ruleset.config
        val modifiers = mutableListOf<CombatModifier>()
        fixed?.let { modifiers += CombatModifier.Combined(it) }
        if (!placed.isAir) {
            if (inMountain(context, placed.hex)) modifiers += CombatModifier.Mountain(config.mountain.defense)
            val nextTo = attackers.filter { !it.isAir && it.hex.isAdjacentTo(placed.hex) }
            val bonus = config.combat.riverDefenseBonus
            if (bonus > 0 && nextTo.isNotEmpty() && nextTo.all { context.map.hasRiver(it.hex, placed.hex) }) {
                modifiers += CombatModifier.River(bonus)
            }
        }
        val type = placed.counter.type
        return Fighter.of(placed.id, type, placed.hex, config.combat.factorOf(type), modifiers)
    }

    private fun inMountain(
        context: GameContext,
        hex: HexCoord,
    ): Boolean = context.map.hex(hex)?.mountain == true

    /**
     * Whether the combat leaves out a target that an attacker stopped by a zone of control has to attack.
     * With `choose_one` the combat has to include one of its open targets; with `all_engaged`, besides, it
     * may not leave out an open target that is [addable] to it (one of another enemy side, one over the
     * limit of the combat system or one of a type the attackers cannot fight is not).
     */
    private fun obligationIssue(
        context: GameContext,
        state: GameState,
        action: GameAction.DeclareCombat,
    ): Rejection? {
        val declared = action.targets.toSet()
        for (attacker in action.attackers) {
            val targets = state.movement.mustAttack[attacker] ?: continue
            val open = openTargets(context, state, attacker, targets)
            // A lapsed obligation (the counter alone may attack none of its targets) binds nothing: the
            // obligation never asks for air support to make an attack possible.
            if (open.none { canFight(context, state, attacker, it) }) continue
            if (open.none { it in declared }) return CombatRejection.ObligationIgnored(attacker, open)
            when (context.ruleset.config.combat.multipleZones) {
                MultipleZonesRule.CHOOSE_ONE -> Unit
                MultipleZonesRule.ALL_ENGAGED -> {
                    val missing = open.filter { it !in declared && addable(context, state, action, it) }
                    if (missing.isNotEmpty()) return CombatRejection.ObligationIgnored(attacker, missing)
                }
            }
        }
        return null
    }

    /**
     * Whether [hex] can join the combat of [action], with the same attackers, and leave it legal, not counting
     * the zone of control obligations.
     */
    private fun addable(
        context: GameContext,
        state: GameState,
        action: GameAction.DeclareCombat,
        hex: HexCoord,
    ): Boolean {
        val joined = action.copy(targets = action.targets + hex)
        return declare(context, state, joined, obligations = false) is Result.Ready
    }

    /**
     * Whether [counter] alone may attack [hex], not counting the zone of control obligations. When this is
     * false for every open target of a counter, its obligation lapses: it never asks for other counters to make
     * an attack possible, as an aircraft of its own would in a combined attack against a hex with an aircraft.
     */
    fun canFight(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        hex: HexCoord,
    ): Boolean {
        val nation = context.counter(counter)?.nation ?: return false
        val side = state.sideOfOrNull(nation) ?: return false
        val action = GameAction.DeclareCombat(side, listOf(hex), listOf(counter))
        return declare(context, state, action, obligations = false) is Result.Ready
    }

    /**
     * The largest group of [targets] that [counter] alone may attack, built in their order: each hex joins if
     * the combat stays legal, not counting the obligations. A hex left out cannot join later either, because
     * for a counter alone more targets only make a combat less legal; so with `all_engaged` the group leaves
     * out nothing that is [addable] and meets the obligation of the counter. Empty when the counter may attack
     * none of them.
     */
    fun largestGroup(
        context: GameContext,
        state: GameState,
        counter: CounterId,
        targets: List<HexCoord>,
    ): List<HexCoord> {
        val nation = context.counter(counter)?.nation ?: return emptyList()
        val side = state.sideOfOrNull(nation) ?: return emptyList()
        val group = mutableListOf<HexCoord>()
        for (hex in targets) {
            val action = GameAction.DeclareCombat(side, group + hex, listOf(counter))
            if (declare(context, state, action, obligations = false) is Result.Ready) group += hex
        }
        return group
    }

    /** Side of the first counter in [hex] that is an enemy of [nation] and has not fought, or null. */
    private fun enemySideIn(
        context: GameContext,
        state: GameState,
        nation: NationId,
        hex: HexCoord,
    ): Side? {
        if (!state.isAtWar(nation)) return null
        val side = state.sideOfOrNull(nation) ?: return null
        return state
            .countersAt(hex)
            .asSequence()
            .filterNot { state.combat.hasFought(it) }
            .mapNotNull { context.counter(it)?.nation }
            .filter { state.isAtWar(it) }
            .mapNotNull { state.sideOfOrNull(it) }
            .firstOrNull { !side.isAlliedWith(it) }
    }

    /** Each attacking nation attacks each defending nation, in id order; then the defenders must share a side. */
    private fun aggression(
        context: GameContext,
        state: GameState,
        attackers: List<Placed>,
        defenders: List<Placed>,
        battle: Battle,
        resolver: CombatResolver,
    ): Result {
        var current = state
        val events = mutableListOf<GameEvent>()
        for (aggressor in nationsOf(attackers)) {
            for (target in nationsOf(defenders)) {
                when (val result = Diplomacy.aggression(context, current, aggressor, target)) {
                    is ActionResult.Rejected -> return Result.Illegal(result.reason)
                    is ActionResult.Applied -> {
                        current = result.state
                        events += result.events
                    }
                }
            }
        }
        val defendingSides = nationsOf(defenders).mapNotNull { current.sideOfOrNull(it) }.toSet()
        if (defendingSides.size > 1) return Result.Illegal(CombatRejection.MixedDefenderSides)
        return Result.Ready(current, events, battle, resolver)
    }

    private fun nationsOf(placed: List<Placed>): List<NationId> =
        placed.map { it.counter.nation }.distinct().sortedBy { it.value }
}

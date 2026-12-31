package com.jesuslcorominas.mesademando.core.game

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.Nation
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.ruleset.differencesFrom
import com.jesuslcorominas.mesademando.core.setup.GameSetup

/**
 * The game engine: starts games and applies actions. Pure: the same state and action always give the
 * same result, and the only source of randomness is the generator stored in the state.
 */
class GameEngine(
    val context: GameContext,
) {
    private val ruleset get() = context.ruleset

    /**
     * The initial state of a game started with [seed]. Every counter of the catalog gets a location:
     * the ones of the initial deployment wait in their territory ([CounterLocation.PendingDeployment]),
     * the rest are in [CounterLocation.Reserve], as the whole deployment of a nation the ruleset defers
     * ([Ruleset.deploysAtStart]). Counter ids are given in catalog order, following
     * the order of the deployment, so the same data always give the same state.
     *
     * The scenario of the setup decides the rest. Each city of the playable area belongs to its owner in
     * [GameSetup.initialCityOwners] or, if it has none there, to the nation of the territory of its hex. Each
     * nation starts on its side and war status of [GameSetup.initialStatus] or, without one, on its side of the
     * catalog and at war as the ruleset says or if a delayed entry of the rules fell before the first turn (it
     * is part of how the scenario starts). The counters of inactive nations start out of the game, as
     * [CounterLocation.Eliminated]: no rule brings them back, nothing counts them, and no event announces them.
     */
    fun start(seed: Long): GameState {
        val start = context.turnSequence.first()
        return GameState(
            mapId = context.map.id,
            catalogId = context.catalog.id,
            setupId = context.setup.id,
            rulesetId = ruleset.id,
            rules = ruleset.config,
            seed = seed,
            rng = RngState.seeded(seed),
            position = start.position,
            turnOrder = start.order,
            counters = initialCounters(),
            cityOwners = initialCityOwners(),
            nations = context.catalog.nations.associate { it.id to initialStatusOf(it) },
        )
    }

    private fun initialStatusOf(nation: Nation): NationStatus {
        val setup = context.setup
        setup.initialStatus[nation.id]?.let { return NationStatus(it.side, it.atWar) }
        val entry = ruleset.config.warEntry.entryOf(nation.id)
        val enteredBefore = entry != null && entry.earliestTurn < setup.firstTurn
        return NationStatus(side = nation.initialSide, atWar = ruleset.atWarAtStart(nation) || enteredBefore)
    }

    /**
     * Applies [action] to [state]. A rejected action leaves the state as it was. A finished game (one with a
     * [GameState.result]) rejects every action with [EngineRejection.GameOver].
     *
     * The engine works on its own copy of the collections of [state] and [action]: changing a list or a map of
     * the caller afterwards never changes the result.
     */
    fun apply(
        state: GameState,
        action: GameAction,
    ): ActionResult = applyOwn(state.ownCopy(), action.ownCopy())

    private fun applyOwn(
        state: GameState,
        action: GameAction,
    ): ActionResult {
        val rejection =
            contextMismatch(state)
                ?: state.result?.let(EngineRejection::GameOver)
                ?: invalidPosition(state)
                ?: wrongSide(state, action)
                ?: structuralIssue(state, action)
        if (rejection != null) return ActionResult.Rejected(rejection)

        val dice = Dice(state.rng)
        val result =
            when (action) {
                is GameAction.EndPhase -> endPhase(state, dice)
                is GameAction.LoseTurn -> loseTurn(state, dice)
                else -> ruleset.resolve(context, state, action, dice)
            }
        return when (result) {
            is ActionResult.Rejected -> result
            is ActionResult.Applied -> {
                val rolls = dice.rolls
                val events = if (rolls.isEmpty()) result.events else result.events + EngineEvent.DiceRolled(rolls)
                ActionResult.Applied(result.state.copy(rng = dice.state), events)
            }
        }
    }

    /** Applies [actions] in order from [initial]. Stops at the first rejected action. */
    fun replay(
        initial: GameState,
        actions: List<GameAction>,
    ): ReplayResult {
        var state = initial
        actions.forEachIndexed { index, action ->
            when (val result = apply(state, action)) {
                is ActionResult.Applied -> state = result.state
                is ActionResult.Rejected -> return ReplayResult.Failed(index, action, result.reason, state)
            }
        }
        return ReplayResult.Completed(state)
    }

    /** Replays a saved game. */
    fun replay(game: SavedGame): ReplayResult = replay(game.initial, game.actions)

    private fun initialCounters(): Map<CounterId, CounterLocation> {
        val catalog = context.catalog
        val locations = LinkedHashMap<CounterId, CounterLocation>()
        for (nation in catalog.nations) {
            val counters = catalog.countersOf(nation.id)
            if (!context.setup.isActive(nation.id)) {
                counters.forEach { locations[it.id] = CounterLocation.Eliminated }
                continue
            }
            val deployments =
                if (ruleset.deploysAtStart(
                        context.setup,
                        nation.id,
                    )
                ) {
                    context.setup.deploymentOf(nation.id)
                } else {
                    emptyList()
                }
            for (type in CounterType.entries) {
                val pool = counters.filter { it.type == type }.iterator()
                for (deployment in deployments) {
                    repeat(deployment.counts[type]) {
                        locations[pool.next().id] = CounterLocation.PendingDeployment(deployment.territory)
                    }
                }
                pool.forEach { locations[it.id] = CounterLocation.Reserve }
            }
        }
        return locations
    }

    private fun initialCityOwners(): Map<CityId, NationId> =
        context.map.hexes
            .mapNotNull { hex ->
                val city = hex.city ?: return@mapNotNull null
                val owner =
                    context.setup.initialCityOwners[city.id]
                        ?: context.map.territoryAt(hex.coord)?.nation
                        ?: return@mapNotNull null
                city.id to owner
            }.toMap()

    private fun endPhase(
        state: GameState,
        dice: Dice,
    ): ActionResult {
        val sequence = context.turnSequence
        // Checked first: when the position has nothing after it, the phase does not close and the hook does not
        // run. The end of the campaign is a step: its hook runs, so the last turn is conquered and judged.
        val step =
            sequence.next(state.position, state.turnOrder, context.setup.lastTurn)
                ?: return ActionResult.Rejected(EngineRejection.NoNextPhase(state.position))
        val closed = ruleset.onPhaseEnd(context, state, step, dice)
        if (closed !is ActionResult.Applied) return closed
        val ended = closed.events + EngineEvent.PhaseEnded(state.position)
        closed.state.result?.let { return finish(closed.state, ended, it) }
        return when (step) {
            is TurnStep.Within ->
                ActionResult.Applied(
                    closed.state.copy(position = step.position),
                    ended + EngineEvent.PhaseStarted(step.position),
                )
            // The new turn is decided after the end-of-phase effects, so its initiative rolls come last.
            is TurnStep.NewTurn -> {
                val start = sequence.startTurn(step.turn, closed.state.turnOrder, dice)
                ActionResult.Applied(
                    closed.state.copy(position = start.position, turnOrder = start.order),
                    ended + EngineEvent.TurnStarted(step.turn, start.order, start.initiative) +
                        EngineEvent.PhaseStarted(start.position),
                )
            }
            // The ruleset found no winner: the campaign ends in a draw.
            TurnStep.CampaignOver -> finish(closed.state, ended, GameResult.Drawn(state.turn, DrawReason.CAMPAIGN_OVER))
        }
    }

    /**
     * Closes phase after phase of the active side, placing first what it can, until its turn or the game is
     * over. A side that also plays first in the next turn does not lose that one.
     */
    private fun loseTurn(
        state: GameState,
        dice: Dice,
    ): ActionResult {
        var current = state
        val events = mutableListOf<GameEvent>()
        while (!current.isOver && current.activeSide == state.activeSide && current.turn == state.turn) {
            for (place in AutoPlacement.placeActive(context, current)) {
                val placed = ruleset.resolve(context, current, place, dice)
                if (placed !is ActionResult.Applied) return placed
                current = placed.state
                events += placed.events
            }
            val closed = endPhase(ruleset.withoutObligations(current), dice)
            if (closed !is ActionResult.Applied) return closed
            current = closed.state
            events += closed.events
        }
        return ActionResult.Applied(current, events)
    }

    /** Ends the game with [result]: the position stays at the phase just closed. */
    private fun finish(
        state: GameState,
        events: List<GameEvent>,
        result: GameResult,
    ): ActionResult = ActionResult.Applied(state.copy(result = result), events + EngineEvent.GameEnded(result))

    private fun invalidPosition(state: GameState): Rejection? =
        context.turnSequence
            .check(state.position, state.turnOrder, context.setup.lastTurn)
            ?.let { EngineRejection.InvalidPosition(state.position, state.turnOrder, it) }

    private fun contextMismatch(state: GameState): Rejection? {
        val checks =
            listOf(
                Triple("map", context.map.id, state.mapId),
                Triple("catalog", context.catalog.id, state.catalogId),
                Triple("setup", context.setup.id, state.setupId),
                Triple("ruleset", ruleset.id.value, state.rulesetId.value),
            )
        val mismatch =
            checks
                .firstOrNull { (_, expected, found) -> expected != found }
                ?.let { (what, expected, found) -> EngineRejection.ContextMismatch(what, expected, found) }
        if (mismatch != null) return mismatch
        val differences = state.rules.differencesFrom(ruleset.config)
        return if (differences.isEmpty()) null else EngineRejection.RulesMismatch(differences)
    }

    private fun wrongSide(
        state: GameState,
        action: GameAction,
    ): Rejection? =
        if (action.side != state.activeSide) EngineRejection.NotActiveSide(state.activeSide, action.side) else null

    private fun structuralIssue(
        state: GameState,
        action: GameAction,
    ): Rejection? =
        when (action) {
            is GameAction.EndPhase, is GameAction.LoseTurn -> null
            is GameAction.PlaceCounter -> ownCounter(state, action, action.counter) ?: onMap(action.hex)
            is GameAction.MoveCounter ->
                ownCounter(state, action, action.counter)
                    ?: if (action.path.isEmpty()) {
                        EngineRejection.EmptyPath
                    } else {
                        action.path.firstNotNullOfOrNull(
                            ::onMap,
                        )
                    }
            is GameAction.DeclareCombat ->
                targetIssue(action.targets)
                    ?: if (action.attackers.isEmpty()) {
                        EngineRejection.NoAttackers
                    } else {
                        distinct(action.attackers)
                            ?: action.attackers.firstNotNullOfOrNull { ownCounter(state, action, it) }
                    }
            is GameAction.Embark ->
                distinct(listOf(action.counter, action.carrier))
                    ?: ownCounter(state, action, action.counter)
                    ?: ownCounter(state, action, action.carrier)
                    ?: action.path.firstNotNullOfOrNull(::onMap)
            is GameAction.Disembark -> ownCounter(state, action, action.counter) ?: onMap(action.hex)
            is GameAction.AdvanceAfterCombat -> ownCounter(state, action, action.counter) ?: onMap(action.hex)
        }

    private fun ownCounter(
        state: GameState,
        action: GameAction,
        id: CounterId,
    ): Rejection? {
        val counter = context.counter(id)
        if (counter == null || id !in state.counters) return EngineRejection.UnknownCounter(id)
        return if (state.sideOfOrNull(counter.nation) != action.side) {
            EngineRejection.NotOwnCounter(id, action.side)
        } else {
            null
        }
    }

    private fun targetIssue(targets: List<HexCoord>): Rejection? {
        if (targets.isEmpty()) return EngineRejection.NoTargets
        targets.firstNotNullOfOrNull(::onMap)?.let { return it }
        val repeated =
            targets
                .groupingBy { it }
                .eachCount()
                .entries
                .firstOrNull { it.value > 1 }
        return repeated?.let { EngineRejection.RepeatedHex(it.key) }
    }

    private fun onMap(hex: HexCoord): Rejection? = if (hex in context.map) null else EngineRejection.HexNotOnMap(hex)

    private fun distinct(counters: List<CounterId>): Rejection? =
        counters
            .groupingBy { it }
            .eachCount()
            .entries
            .firstOrNull { it.value > 1 }
            ?.let { EngineRejection.RepeatedCounter(it.key) }
}

/** Outcome of replaying a list of actions. */
sealed interface ReplayResult {
    data class Completed(
        val state: GameState,
    ) : ReplayResult

    /** The action at [index] was rejected; [state] is the state just before it. */
    data class Failed(
        val index: Int,
        val action: GameAction,
        val reason: Rejection,
        val state: GameState,
    ) : ReplayResult
}

/**
 * A game as it is saved and shared: its initial state (with the seed) and every action played. [seats] (who
 * plays each side) and [aiProfile] (the id of the profile of the AI of the game) are saved with it when
 * known; replaying the game needs neither: the AI plays through ordinary actions.
 */
data class SavedGame(
    val initial: GameState,
    val actions: List<GameAction>,
    val seats: PlayerSeats? = null,
    val aiProfile: String? = null,
) {
    init {
        require(aiProfile == null || aiProfile.isNotBlank()) { "The AI profile id must not be blank" }
    }
}

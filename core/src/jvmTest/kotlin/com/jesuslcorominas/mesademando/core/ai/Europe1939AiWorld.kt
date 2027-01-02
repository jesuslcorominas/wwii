package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File

/** The real Europe 1939 data, whole games played by the AI on them and small scenes built on top. */
object Europe1939AiWorld {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val testDataDir =
        File(requireNotNull(System.getProperty("wwii.testDataDir")) { "wwii.testDataDir is not set" })
    val map by lazy { MapJson.decode(File(dataDir, "maps/europe-1939.json").readText()) }
    val catalog by lazy { CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText()) }
    val setup by lazy { SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog) }

    fun context(preset: RulesPreset) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    /** The test scenario (`data-test/`): a short game on part of the map with some of the nations. */
    val scenario by lazy {
        SetupJson.decode(File(testDataDir, "setup/prueba-frente-oeste.json").readText(), catalog)
    }

    fun scenarioContext(preset: RulesPreset) = GameContext(map, catalog, scenario, StandardRuleset(preset.config))

    /** Every game the app offers: each setup of `data/setup/`, the campaign and the scenarios, by file name. */
    val setups: List<GameSetup> by lazy {
        File(dataDir, "setup")
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .sortedBy { it.name }
            .map { SetupJson.decode(it.readText(), catalog) }
    }

    /** The scenarios the app offers: every setup of `data/setup/` with a region, by file name. */
    val scenarios: List<GameSetup> by lazy { setups.filter { it.region != null } }

    fun context(
        setup: GameSetup,
        preset: RulesPreset,
    ) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    /**
     * A game played by one player for every side, with the turn each action was played in and the time of each
     * side's turn in nanoseconds.
     */
    class Played(
        val start: GameState,
        val actions: List<GameAction>,
        val actionTurns: List<Int>,
        val events: List<GameEvent>,
        val end: GameState,
        val turnNanos: List<Long>,
    )

    private val games = HashMap<String, Played>()

    /** The whole game of [preset] with [seed] and [profile], played once per test run. */
    fun game(
        preset: RulesPreset,
        seed: Long,
        profile: AiProfile,
    ): Played =
        synchronized(games) {
            games.getOrPut("${preset.id}/$seed/${profile.id}") { play(context(preset), seed, HeuristicAi(profile)) }
        }

    /**
     * Plays from the start with [player] for every side until the game ends or turn [maxTurns] is over. Fails
     * if a turn of the player does not move the game on.
     */
    fun play(
        context: GameContext,
        seed: Long,
        player: AiPlayer,
        maxTurns: Int = Int.MAX_VALUE,
    ): Played {
        val start = GameEngine(context).start(seed)
        val actions = ArrayList<GameAction>()
        val actionTurns = ArrayList<Int>()
        val events = ArrayList<GameEvent>()
        val times = ArrayList<Long>()
        var state = start
        while (!state.isOver && state.turn <= maxTurns) {
            val before = state.position
            val began = System.nanoTime()
            val turn = AiTurn.playTurn(player, context, state)
            times += System.nanoTime() - began
            actions += turn.actions
            repeat(turn.actions.size) { actionTurns += before.turn }
            events += turn.events
            check(turn.state.isOver || turn.state.activeSide != before.side || turn.state.turn != before.turn) {
                "The AI stopped in ${turn.state.position}"
            }
            state = turn.state
        }
        return Played(start, actions, actionTurns, events, state, times)
    }

    /** The state after every side has deployed with the AI: turn 1, the first side's reinforcements. */
    fun afterDeployment(context: GameContext): GameState {
        var state = GameEngine(context).start(SCENE_SEED)
        val player = HeuristicAi()
        while (state.turn == 0) state = player.playPhase(context, state).state
        return state
    }

    /** [this] with every counter on the board within [radius] of [center] sent back to the reserve. */
    fun GameState.cleared(
        center: HexCoord,
        radius: Int,
    ): GameState {
        var state = this
        for ((id, location) in counters.entries.sortedBy { it.key.value }) {
            val hex = (location as? CounterLocation.OnMap)?.hex ?: continue
            if (hex.distanceTo(center) <= radius) state = state.withCounter(id, CounterLocation.Reserve)
        }
        return state
    }

    /** [this] with every counter of [nation] on the board back in the reserve. */
    fun GameState.withoutCountersOf(nation: String): GameState =
        counters.entries
            .filter { (id, at) ->
                at is CounterLocation.OnMap && catalog.counters.first { it.id == id }.nation == NationId(nation)
            }.fold(this) { state, (id, _) -> state.withCounter(id, CounterLocation.Reserve) }

    /** Counters of [nation] and [type] in the reserve of [state], by id. */
    fun GameState.reserveOf(
        nation: String,
        type: CounterType = CounterType.LAND,
    ): List<CounterId> =
        counters.entries
            .filter { (id, location) ->
                val counter = catalog.counters.first { it.id == id }
                location == CounterLocation.Reserve && counter.nation == NationId(nation) && counter.type == type
            }.map { it.key }
            .sortedBy { it.value }

    fun GameState.placed(
        counter: CounterId,
        hex: HexCoord,
    ): GameState = withCounter(counter, CounterLocation.OnMap(hex))

    private const val SCENE_SEED = 1939L
}

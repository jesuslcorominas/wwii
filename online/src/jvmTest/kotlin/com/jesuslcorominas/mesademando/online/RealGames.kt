package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.ruleset.json.RulesJson
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File

/** The scenarios of `data/` with their rulesets, and how the AI plays them. */
object RealGames {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map by lazy { MapJson.decode(File(dataDir, "maps/europe-1939.json").readText()) }
    private val catalog by lazy { CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText()) }

    private fun texts(folder: String) =
        File(dataDir, folder)
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .sortedBy { it.name }
            .map { it.readText() }

    private val scenarios by lazy { texts("setup").map { SetupJson.decode(it, catalog) }.filter { it.region != null } }
    private val rulesets by lazy { texts("rulesets").map(RulesJson::decode) }

    /** The engine of every scenario with every ruleset, by the ids of both. */
    val engines: Map<Pair<String, String>, GameEngine> by lazy {
        scenarios
            .flatMap { setup ->
                rulesets.map { rules ->
                    (setup.id to rules.id) to
                        GameEngine(GameContext(map, catalog, setup, StandardRuleset(rules.config)))
                }
            }.toMap()
    }

    /** A game for two of the scenario and the ruleset [ids], which [engine] plays. */
    fun setupOf(
        ids: Pair<String, String>,
        engine: GameEngine,
    ): OnlineGameSetup {
        val first = engine.start(0).activeSide
        val sides = engine.context.playingSides
        // The creator has the last side, so it is not always who starts.
        val seats = sides.associateWith { if (it == sides.last()) 0 else 1 }
        return TestWorld.TWO.copy(
            scenario = ids.first,
            ruleset = ids.second,
            sides = seats,
            firstSeat = seats.getValue(first),
        )
    }

    private val ai = HeuristicAi()

    /** The actions of the phase, in the submissions they are sent in: whatever throws dice ends one. */
    fun phase(
        engine: GameEngine,
        state: GameState,
    ): List<List<GameAction>> {
        val pieces = mutableListOf(mutableListOf<GameAction>())
        var current = state
        for (action in ai.playPhase(engine.context, state).actions) {
            pieces.last() += action
            val next =
                (engine.apply(current, action) as ActionResult.Applied).state
            if (next.rng != current.rng) pieces += mutableListOf<GameAction>()
            current = next
        }
        return pieces.filter { it.isNotEmpty() }
    }
}

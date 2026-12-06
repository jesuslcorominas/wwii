package com.jesuslcorominas.wwii.ui.board

import com.jesuslcorominas.wwii.core.catalog.json.CatalogJson
import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.StandardRuleset
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.map.json.MapJson
import com.jesuslcorominas.wwii.core.reinforcement.Placement
import com.jesuslcorominas.wwii.core.ruleset.json.RulesJson
import com.jesuslcorominas.wwii.core.setup.json.SetupJson

/**
 * Which data the sample game is played with, by id. The only place that names them: the files are
 * `files/data/<kind>/<id>.json` and `files/relief/<map>/` among the resources.
 */
data class GameDataIds(
    val map: String,
    val catalog: String,
    val setup: String,
    val ruleset: String,
) {
    val mapPath: String get() = "$DATA/maps/$map.json"
    val catalogPath: String get() = "$DATA/catalogs/$catalog.json"
    val setupPath: String get() = "$DATA/setup/$setup.json"
    val rulesetPath: String get() = "$DATA/rulesets/$ruleset.json"
    val reliefDir: String get() = "files/relief/$map"

    private companion object {
        const val DATA = "files/data"
    }
}

/** The sample campaign the app opens while there are no menus (#23). */
object SampleCampaign {
    val ids =
        GameDataIds(
            map = "europe-1939",
            catalog = "europe-1939",
            setup = "europe-1939",
            ruleset = "europe-1939-classic",
        )

    /** Seed of the sample game. Any value works: it only fixes the dice of a game nobody plays yet. */
    const val SEED: Long = 1939L
}

/** Paths of the board's own resources. */
object BoardResources {
    const val STYLE = "files/board/board-style.json"
    const val TOKENS = "files/tokens/tokens.json"
}

/** Everything a board needs to draw a game, already parsed. */
class BoardData(
    val context: GameContext,
    val manifest: ReliefManifest,
    val reliefDir: String,
    val style: BoardStyle,
) {
    val geometry: BoardGeometry = BoardGeometry.of(manifest)
    val mapLayers: MapLayers = MapLayers.of(context.map, geometry)

    companion object {
        /**
         * Builds the board data from the text of each file, read by [read] from its resource path.
         * `core` validates the game data; a file that does not fit throws.
         */
        suspend fun load(
            ids: GameDataIds,
            read: suspend (String) -> String,
        ): BoardData {
            val map = MapJson.decode(read(ids.mapPath))
            val catalog = CatalogJson.decode(read(ids.catalogPath))
            val setup = SetupJson.decode(read(ids.setupPath), catalog)
            val rules = RulesJson.decode(read(ids.rulesetPath))
            val context = GameContext(map, catalog, setup, StandardRuleset(rules.config))
            return forGame(context, read)
        }

        /**
         * The board data of a game already set up, such as the one the new game screen starts: the relief
         * of its map (`files/relief/<map id>/`) and the board style, read by [read].
         */
        suspend fun forGame(
            context: GameContext,
            read: suspend (String) -> String,
        ): BoardData {
            val reliefDir = "$RELIEF/${context.map.id}"
            val manifest = ReliefManifest.parse(read("$reliefDir/manifest.json"))
            require(manifest.map == context.map.id) { "Relief ${manifest.map} is not for map ${context.map.id}" }
            val tokens = DesignTokens.parse(read(BoardResources.TOKENS))
            val style = BoardStyle.parse(read(BoardResources.STYLE), tokens)
            return BoardData(context, manifest, reliefDir, style)
        }

        private const val RELIEF = "files/relief"
    }
}

/**
 * Starting positions for a game that nobody has deployed yet, placed automatically until the deployment
 * screen (#21).
 */
object AutoDeployment {
    /**
     * [state] with every counter waiting to be deployed by a playing side put, in counter id order, on
     * the hex where `core` lets that side place it that holds the fewest counters so far (the first of
     * them on a tie), so the sample spreads over each territory. Counters `core` places by itself when
     * the deployment closes (the neutrals) are left pending, as are those with no legal hex.
     */
    fun place(
        context: GameContext,
        state: GameState,
    ): GameState {
        var placed = state
        val playing = state.turnOrder.toSet()
        val occupancy = HashMap<HexCoord, Int>()
        for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
            val pending = location as? CounterLocation.PendingDeployment ?: continue
            val counter = context.counter(id) ?: continue
            val side = placed.sideOfOrNull(counter.nation) ?: continue
            if (side !in playing) continue
            val hexes = Placement.deploymentHexes(context, placed, pending.territory, counter.type, side)
            val hex = hexes.minByOrNull { occupancy[it] ?: 0 } ?: continue
            occupancy[hex] = (occupancy[hex] ?: 0) + 1
            placed = placed.withCounter(id, CounterLocation.OnMap(hex))
        }
        return placed
    }

    /**
     * A new game of [context] started with [seed], with the deployment placed and closed by every side
     * in turn, so `core` places what it places by itself and the first campaign turn begins. If `core`
     * rejects closing a deployment, the game stays at that point.
     */
    fun start(
        context: GameContext,
        seed: Long,
    ): GameState = deploy(context, GameEngine(context).start(seed))

    /**
     * [initial], a game still in its initial deployment, with the deployment placed as in [place] and closed
     * by every side in turn. It stands in for the deployment screen (#21) for the games the menus start.
     */
    fun deploy(
        context: GameContext,
        initial: GameState,
    ): GameState {
        val engine = GameEngine(context)
        var state = place(context, initial)
        val deploymentTurn = state.turn
        repeat(state.turnOrder.size) {
            if (state.turn != deploymentTurn) return state
            val result = engine.apply(state, GameAction.EndPhase(state.activeSide))
            state = (result as? ActionResult.Applied)?.state ?: return state
        }
        return state
    }
}

package com.jesuslcorominas.wwii.ui.board

import com.jesuslcorominas.wwii.core.catalog.json.CatalogJson
import com.jesuslcorominas.wwii.core.game.ActionResult
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.ReplayResult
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
 * screen (#21). The deployment is played with ordinary engine actions, so a game started this way is its
 * initial state plus actions, like any other, and saves and replays as such.
 */
object AutoDeployment {
    /**
     * The actions that deploy [initial], a game still in its initial deployment: each side, when its
     * deployment phase comes, places every counter it has waiting, in counter id order, on the hex where
     * `core` lets it place it that holds the fewest counters so far (the first of them on a tie), so the
     * counters spread over each territory, and then closes its phase. Counters `core` places by itself
     * when the deployment closes (the neutrals) are left to it, as are those with no legal hex. If `core`
     * rejects closing a deployment, the actions stop there.
     */
    fun actions(
        context: GameContext,
        initial: GameState,
    ): List<GameAction> {
        val engine = GameEngine(context)
        val actions = ArrayList<GameAction>()
        val occupancy = HashMap<HexCoord, Int>()
        var state = initial
        val deploymentTurn = initial.turn
        repeat(initial.turnOrder.size) {
            if (state.turn != deploymentTurn) return actions
            val side = state.activeSide
            for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
                val pending = location as? CounterLocation.PendingDeployment ?: continue
                val counter = context.counter(id) ?: continue
                if (state.sideOfOrNull(counter.nation) != side) continue
                val hexes = Placement.deploymentHexes(context, state, pending.territory, counter.type, side)
                val hex = hexes.minByOrNull { occupancy[it] ?: 0 } ?: continue
                val place = GameAction.PlaceCounter(side, id, hex)
                val placed = engine.apply(state, place) as? ActionResult.Applied ?: continue
                occupancy[hex] = (occupancy[hex] ?: 0) + 1
                state = placed.state
                actions += place
            }
            val end = GameAction.EndPhase(side)
            state = (engine.apply(state, end) as? ActionResult.Applied)?.state ?: return actions
            actions += end
        }
        return actions
    }

    /**
     * A new game of [context] started with [seed], with the deployment placed and closed by every side
     * in turn ([actions]), so `core` places what it places by itself and the first campaign turn begins.
     */
    fun start(
        context: GameContext,
        seed: Long,
    ): GameState = deploy(context, GameEngine(context).start(seed))

    /** [initial] after its [actions]. */
    fun deploy(
        context: GameContext,
        initial: GameState,
    ): GameState =
        when (val replay = GameEngine(context).replay(initial, actions(context, initial))) {
            is ReplayResult.Completed -> replay.state
            // The engine is pure: the actions it accepted once from the same state are accepted again.
            is ReplayResult.Failed -> replay.state
        }
}

package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.ui.geometry.Rect
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.ruleset.json.RulesJson
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import com.jesuslcorominas.mesademando.ui.gamedata.DataNames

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

    /** The whole map, with the playable area of a scenario marked on it (see [MapLayers.of]). */
    val mapLayers: MapLayers = MapLayers.of(context.fullMap, geometry, context.map)

    /**
     * What the camera frames and never leaves: the whole relief or, in a scenario with a region, the rectangle
     * around the hexes of its playable area. The camera adds half a hex of margin.
     */
    val cameraBounds: Rect =
        if (mapLayers.outsideScenario.isEmpty()) {
            geometry.bounds
        } else {
            val centres = context.map.hexes.map { geometry.center(it.coord) }
            val halfWidth = geometry.hexWidth / 2f
            val halfHeight = geometry.hexHeight / 2f
            Rect(
                centres.minOf { it.x } - halfWidth,
                centres.minOf { it.y } - halfHeight,
                centres.maxOf { it.x } + halfWidth,
                centres.maxOf { it.y } + halfHeight,
            )
        }

    companion object {
        /**
         * Builds the board data from the text of each file, read by [read] from its resource path.
         * `core` validates the game data; a file that does not fit throws. With [names], the data are named by them.
         */
        suspend fun load(
            ids: GameDataIds,
            names: DataNames? = null,
            read: suspend (String) -> String,
        ): BoardData {
            val map = MapJson.decode(read(ids.mapPath))
            val catalog = CatalogJson.decode(read(ids.catalogPath))
            val setup = SetupJson.decode(read(ids.setupPath), catalog)
            val rules = RulesJson.decode(read(ids.rulesetPath))
            val named = names?.applyTo(catalog) ?: catalog
            val context =
                GameContext(
                    names?.applyTo(map) ?: map,
                    named,
                    names?.applyTo(setup, named) ?: setup,
                    StandardRuleset(rules.config),
                )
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
 * The automatic deployment: the «automatic deployment» of the deployment panel, the deployment of the sides
 * the person does not play, and the sample games of the tests. It is played with ordinary engine actions, so
 * a game deployed this way is its initial state plus actions, like any other, and saves and replays as such.
 */
object AutoDeployment {
    /**
     * The placements that leave the active side of [state] with nothing to place: each counter the ruleset
     * offers it ([com.jesuslcorominas.mesademando.core.game.Ruleset.placements]), in counter id order, goes on the
     * offered hex that holds the fewest counters so far (the first of them on a tie), so the counters spread
     * over each territory. It does not close the phase. A placement the engine rejects is skipped.
     */
    fun placeActive(
        context: GameContext,
        state: GameState,
    ): List<GameAction.PlaceCounter> {
        val engine = GameEngine(context)
        val side = state.activeSide
        val occupancy = HashMap<HexCoord, Int>()
        for (location in state.counters.values) {
            val hex = (location as? CounterLocation.OnMap)?.hex ?: continue
            occupancy[hex] = (occupancy[hex] ?: 0) + 1
        }
        val placements = ArrayList<GameAction.PlaceCounter>()
        var current = state
        for ((id, hexes) in context.ruleset
            .placements(context, state)
            .entries
            .sortedBy { it.key.value }) {
            val hex = hexes.minByOrNull { occupancy[it] ?: 0 } ?: continue
            val place = GameAction.PlaceCounter(side, id, hex)
            current = (engine.apply(current, place) as? ActionResult.Applied)?.state ?: continue
            occupancy[hex] = (occupancy[hex] ?: 0) + 1
            placements += place
        }
        return placements
    }

    /**
     * The actions that deploy [initial], a game still in its initial deployment: each side, when its
     * deployment phase comes, places what it has waiting ([placeActive]) and then closes its phase. Counters
     * `core` places by itself when the deployment closes (the neutrals) are left to it, as are those with no
     * legal hex. If `core` rejects closing a deployment, the actions stop there.
     */
    fun actions(
        context: GameContext,
        initial: GameState,
    ): List<GameAction> {
        val engine = GameEngine(context)
        val actions = ArrayList<GameAction>()
        var state = initial
        val deploymentTurn = initial.turn
        repeat(initial.turnOrder.size) {
            if (state.turn != deploymentTurn) return actions
            for (place in placeActive(context, state)) {
                state = (engine.apply(state, place) as? ActionResult.Applied)?.state ?: continue
                actions += place
            }
            val end = GameAction.EndPhase(state.activeSide)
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

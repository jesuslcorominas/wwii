package com.jesuslcorominas.mesademando.ui.board

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Loads relief tiles on demand and keeps the last [capacity] of them. The coarsest level is loaded
 * whole at the start and never evicted: it is what the board shows under a tile that is still loading.
 * The capacity must cover every tile a view can show ([TilePlan.cacheCapacity]); with less, tiles in
 * view would evict each other and be loaded again on every frame.
 *
 * [read] gives the bytes of a resource path and [decode] turns them into an image; both come from the
 * caller so this class does not depend on how resources are packed.
 */
@Stable
class TileLoader(
    private val reliefDir: String,
    private val manifest: ReliefManifest,
    private val scope: CoroutineScope,
    private val read: suspend (String) -> ByteArray,
    private val decode: (ByteArray) -> ImageBitmap,
) {
    /**
     * How many tiles are kept besides the pinned ones. Set from the viewport by the board; until then,
     * every tile of every level but the coarsest.
     */
    var capacity: Int =
        manifest.levels
            .sortedBy { it.hexWidth }
            .drop(1)
            .sumOf { it.columns * it.rows }
        set(value) {
            field = value
            trim()
        }

    private val pinned = HashMap<TileKey, ImageBitmap>()
    private val cache = LinkedHashMap<TileKey, ImageBitmap>()
    private val loading = HashSet<TileKey>()
    private val failed = HashSet<TileKey>()

    /** Bumped whenever a tile arrives, so the board redraws. */
    var version by mutableIntStateOf(0)
        private set

    /**
     * Loads [tiles] and keeps them for good. A tile that cannot be read is left out, as in [get]: the board
     * then shows the tiles of the level it draws, and nothing under them.
     */
    suspend fun pin(tiles: List<PlacedTile>) {
        for (tile in tiles) {
            load(tile.key)?.let { pinned[tile.key] = it }
        }
        version++
    }

    /** The tile if it is loaded; otherwise starts loading it and returns null. */
    fun get(key: TileKey): ImageBitmap? {
        pinned[key]?.let { return it }
        val cached = cache.remove(key)
        if (cached != null) {
            cache[key] = cached
            return cached
        }
        if (key !in loading && key !in failed) request(key)
        return null
    }

    private fun request(key: TileKey) {
        loading += key
        scope.launch {
            val image = load(key)
            loading -= key
            if (image == null) {
                failed += key
                return@launch
            }
            cache[key] = image
            trim()
            version++
        }
    }

    // Decoding a PNG takes milliseconds: off the UI thread where the platform has others. A tile that
    // cannot be read or decoded gives null; cancelling the board still cancels the load.
    private suspend fun load(key: TileKey): ImageBitmap? =
        try {
            withContext(Dispatchers.Default) { decode(read(pathOf(key))) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    private fun trim() {
        while (cache.size > capacity) cache.remove(cache.keys.first())
    }

    private fun pathOf(key: TileKey): String = "$reliefDir/${manifest.tilePath(key.z, key.x, key.y)}"
}

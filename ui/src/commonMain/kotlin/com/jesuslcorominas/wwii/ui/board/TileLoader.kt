package com.jesuslcorominas.wwii.ui.board

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Loads relief tiles on demand and keeps the last [capacity] of them. The coarsest level is loaded
 * whole at the start and never evicted: it is what the board shows under a tile that is still loading.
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
    private val capacity: Int = DEFAULT_CAPACITY,
) {
    private val pinned = HashMap<TileKey, ImageBitmap>()
    private val cache = LinkedHashMap<TileKey, ImageBitmap>()
    private val loading = HashSet<TileKey>()
    private val failed = HashSet<TileKey>()

    /** Bumped whenever a tile arrives, so the board redraws. */
    var version by mutableIntStateOf(0)
        private set

    /** Loads [tiles] and keeps them for good. */
    suspend fun pin(tiles: List<PlacedTile>) {
        for (tile in tiles) {
            pinned[tile.key] = decode(read(pathOf(tile.key)))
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
            // Decoding a PNG takes milliseconds: off the UI thread where the platform has others.
            val image = runCatching { withContext(Dispatchers.Default) { decode(read(pathOf(key))) } }.getOrNull()
            loading -= key
            if (image == null) {
                failed += key
                return@launch
            }
            cache[key] = image
            while (cache.size > capacity) cache.remove(cache.keys.first())
            version++
        }
    }

    private fun pathOf(key: TileKey): String = "$reliefDir/${manifest.tilePath(key.z, key.x, key.y)}"

    private companion object {
        // Enough for a large desktop window at the finest level plus a margin for panning.
        const val DEFAULT_CAPACITY = 96
    }
}

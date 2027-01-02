package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.SeedMix
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The halves of the seed of the rooms [player] has created in this device. All of them are in one text, so they
 * are known without listing the store, and only one change is made at a time.
 */
internal class RoomSeeds(
    private val store: OnlineStore,
    private val player: PlayerId,
    private val randomHex: () -> String,
) {
    private val changing = Mutex()

    /** The half of each room, or null if the device could not read them. A text that is not valid has none. */
    suspend fun read(): Map<OnlineGameId, String>? =
        when (val stored = store.read(player, KEY)) {
            StoredText.Failed -> null
            StoredText.Nothing -> emptyMap()
            is StoredText.Found -> decode(stored.text)
        }

    /** The half of [id], which is made and saved if there is none; null if it is not safe in the device. */
    suspend fun halfFor(id: OnlineGameId): String? =
        changing.withLock {
            // Without knowing the others, writing would lose them.
            val halves = read() ?: return null
            halves[id] ?: randomHex().takeIf { write(halves + (id to it)) }
        }

    /** If it cannot be removed, it is tried again the next time the app opens. */
    suspend fun remove(id: OnlineGameId) {
        changing.withLock {
            val halves = read().orEmpty()
            val rest = halves - id
            when {
                id !in halves -> Unit
                rest.isEmpty() -> store.remove(player, KEY)
                else -> write(rest)
            }
        }
    }

    private suspend fun write(halves: Map<OnlineGameId, String>): Boolean =
        store.write(
            player,
            KEY,
            Json.encodeToString(RoomSeedsDocument(FORMAT, halves.entries.associate { (id, half) -> id.value to half })),
        )

    private fun decode(text: String): Map<OnlineGameId, String> =
        try {
            val document = Json.decodeFromString<RoomSeedsDocument>(text)
            if (document.formatVersion == FORMAT) {
                document.halves
                    .filterValues(SeedMix::isHalf)
                    .entries
                    .associate { (id, half) -> OnlineGameId(id) to half }
            } else {
                emptyMap()
            }
        } catch (_: IllegalArgumentException) {
            emptyMap()
        }

    private companion object {
        const val KEY = "rooms"
        const val FORMAT = 1
    }
}

@Serializable
private data class RoomSeedsDocument(
    val formatVersion: Int,
    val halves: Map<String, String>,
)

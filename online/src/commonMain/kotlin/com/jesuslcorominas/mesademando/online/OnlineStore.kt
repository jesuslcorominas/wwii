package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** What [OnlineStore.read] gives. */
sealed interface StoredText {
    data class Found(
        val text: String,
    ) : StoredText

    data object Nothing : StoredText

    /** It could not be read, so it is not known whether there is something. */
    data object Failed : StoredText
}

/**
 * What the online games keep in the device, apart for each player. Each platform implements it; what the texts
 * hold is only the business of this module. It never throws.
 */
interface OnlineStore {
    suspend fun read(
        player: PlayerId,
        key: String,
    ): StoredText

    /** Whether [text] is already safe: it has to be there even if the app dies right after. */
    suspend fun write(
        player: PlayerId,
        key: String,
        text: String,
    ): Boolean

    suspend fun remove(
        player: PlayerId,
        key: String,
    )

    /** Everything of [player], when they delete their account. */
    suspend fun clear(player: PlayerId)
}

/** An [OnlineStore] in memory, for the screens and the tests. */
class InMemoryOnlineStore : OnlineStore {
    private val texts = MutableStateFlow(emptyMap<Pair<PlayerId, String>, String>())

    override suspend fun read(
        player: PlayerId,
        key: String,
    ): StoredText = texts.value[player to key]?.let(StoredText::Found) ?: StoredText.Nothing

    override suspend fun write(
        player: PlayerId,
        key: String,
        text: String,
    ): Boolean {
        texts.update { it + (player to key to text) }
        return true
    }

    override suspend fun remove(
        player: PlayerId,
        key: String,
    ) {
        texts.update { it - (player to key) }
    }

    override suspend fun clear(player: PlayerId) {
        texts.update { all -> all.filterKeys { (owner, _) -> owner != player } }
    }
}

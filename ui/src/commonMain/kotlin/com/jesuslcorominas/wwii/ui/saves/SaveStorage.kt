package com.jesuslcorominas.wwii.ui.saves

import androidx.compose.runtime.Composable

/**
 * Where the saved games of this device live: named texts, one per game. Files on Android, iOS and desktop
 * (written to a temporary file and renamed, so a write is never left half done) and `localStorage` on the
 * web. See `docs/decisiones/0034-formato-de-partida-guardada.md`.
 *
 * No member throws: every failure of the platform (no space, quota exceeded, permissions) comes back as a
 * result, so a damaged or full storage never stops the app.
 */
interface SaveStorage {
    /** Names of the entries stored, in no particular order. */
    fun names(): StorageResult<List<String>>

    /** The text of [name]; [StorageResult.Ok] with null when there is no such entry. */
    fun read(name: String): StorageResult<String?>

    /** Writes [text] as [name], replacing what was there. */
    fun write(
        name: String,
        text: String,
    ): StorageResult<Unit>

    /** Removes [name]; removing an entry that is not there succeeds. */
    fun delete(name: String): StorageResult<Unit>
}

/** Result of a [SaveStorage] operation. */
sealed interface StorageResult<out T> {
    data class Ok<T>(
        val value: T,
    ) : StorageResult<T>

    /** The platform refused: [detail] says why, for logs; it is not shown to players. */
    data class Failed(
        val detail: String,
    ) : StorageResult<Nothing>
}

/** Runs [block], turning anything the platform throws into [StorageResult.Failed]. */
internal inline fun <T> storageCall(block: () -> T): StorageResult<T> =
    try {
        StorageResult.Ok(block())
    } catch (e: Exception) {
        StorageResult.Failed(e.message ?: e::class.simpleName ?: "storage error")
    }

/** A [SaveStorage] in memory, for tests and previews. */
class InMemorySaveStorage : SaveStorage {
    private val entries = LinkedHashMap<String, String>()

    override fun names(): StorageResult<List<String>> = StorageResult.Ok(entries.keys.toList())

    override fun read(name: String): StorageResult<String?> = StorageResult.Ok(entries[name])

    override fun write(
        name: String,
        text: String,
    ): StorageResult<Unit> {
        entries[name] = text
        return StorageResult.Ok(Unit)
    }

    override fun delete(name: String): StorageResult<Unit> {
        entries.remove(name)
        return StorageResult.Ok(Unit)
    }
}

/** The [SaveStorage] of this platform, remembered for the composition. */
@Composable
internal expect fun rememberSaveStorage(): SaveStorage

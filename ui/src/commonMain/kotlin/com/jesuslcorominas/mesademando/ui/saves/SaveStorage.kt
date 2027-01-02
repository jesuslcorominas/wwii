package com.jesuslcorominas.mesademando.ui.saves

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

    /**
     * The platform refused: [detail] says why, for logs; it is not shown to players. [full] when the
     * device or the browser has no room left.
     */
    data class Failed(
        val detail: String,
        val full: Boolean = false,
    ) : StorageResult<Nothing>

    companion object {
        /** A failure for [error], [Failed.full] when its message says there is no room left. */
        fun failed(error: Throwable): Failed {
            val detail = error.message ?: error::class.simpleName ?: "storage error"
            val text = detail.lowercase()
            return Failed(detail, full = NO_ROOM.any { it in text })
        }

        // What the platforms say when they are full: errno ENOSPC, Windows' message in English and the
        // QuotaExceededError of the browsers. The text depends on the system and its language: the files of
        // Android and desktop also check the free space (FileSaveStorage).
        private val NO_ROOM = listOf("no space left", "enospc", "not enough space", "disk full", "quota")
    }
}

/** Runs [block], turning anything the platform throws into [StorageResult.Failed]. */
internal inline fun <T> storageCall(block: () -> T): StorageResult<T> =
    try {
        StorageResult.Ok(block())
    } catch (e: Exception) {
        StorageResult.failed(e)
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

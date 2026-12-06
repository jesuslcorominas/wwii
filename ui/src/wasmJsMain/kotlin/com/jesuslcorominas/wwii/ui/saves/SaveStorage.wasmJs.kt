package com.jesuslcorominas.wwii.ui.saves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.browser.localStorage

/**
 * Saved games of the web app, in `localStorage` under keys `saves/<name>`. Each `setItem` replaces the whole
 * value at once. The browser keeps about 5 MB per site: when it is full, `setItem` throws and the write comes
 * back as [StorageResult.Failed].
 */
private class LocalStorageSaveStorage : SaveStorage {
    override fun names(): StorageResult<List<String>> =
        jsCall {
            (0 until localStorage.length)
                .mapNotNull { localStorage.key(it) }
                .filter { it.startsWith(PREFIX) }
                .map { it.removePrefix(PREFIX) }
        }

    override fun read(name: String): StorageResult<String?> = jsCall { localStorage.getItem(PREFIX + name) }

    override fun write(
        name: String,
        text: String,
    ): StorageResult<Unit> = jsCall { localStorage.setItem(PREFIX + name, text) }

    override fun delete(name: String): StorageResult<Unit> = jsCall { localStorage.removeItem(PREFIX + name) }

    // A JavaScript error (QuotaExceededError) reaches Kotlin/Wasm as a JsException: caught as any Throwable.
    private inline fun <T> jsCall(block: () -> T): StorageResult<T> =
        try {
            StorageResult.Ok(block())
        } catch (e: Throwable) {
            StorageResult.Failed(e.message ?: "localStorage error")
        }

    private companion object {
        const val PREFIX = "saves/"
    }
}

@Composable
internal actual fun rememberSaveStorage(): SaveStorage = remember { LocalStorageSaveStorage() }

package com.jesuslcorominas.mesademando.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.browser.localStorage
import kotlinx.browser.window

/**
 * The settings in `localStorage`. The browser may refuse it (storage blocked, private mode, quota exceeded):
 * then a read gives nothing, so the setting takes its default, and a write is lost, so the change lasts only
 * this session. A JavaScript error reaches Kotlin/Wasm as a JsException: caught as any Throwable.
 */
private class LocalStorageStore : KeyValueStore {
    override fun getString(key: String): String? =
        try {
            localStorage.getItem(key)
        } catch (_: Throwable) {
            null
        }

    override fun putString(
        key: String,
        value: String,
    ) {
        try {
            localStorage.setItem(key, value)
        } catch (_: Throwable) {
            // Not saved: the setting goes on in memory for this session.
        }
    }
}

@Composable
internal actual fun rememberKeyValueStore(): KeyValueStore = remember { LocalStorageStore() }

// navigator.language is left alone by the override of navigator.languages in index.html.
internal actual fun systemLanguageTag(): String = window.navigator.language

internal actual val platformHasVibration: Boolean = false

private val LocalAppLocale = staticCompositionLocalOf { window.navigator.language }

@Composable
internal actual fun provideAppLocale(code: String): ProvidedValue<*> = LocalAppLocale.provides(code)

@Composable
internal actual fun rememberAppLocaleApplier(): (String) -> Unit = ::applyAppLocale

/** Sets the language saved in the settings before the first composition. */
fun applyStoredAppLocale() {
    applyAppLocale(storedLanguageCode(LocalStorageStore()))
}

// The Compose resources read navigator.languages, which answers with window.__customLocale when set.
private fun applyAppLocale(code: String) {
    js("window.__customLocale = code")
}

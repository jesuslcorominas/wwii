package com.jesuslcorominas.wwii.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.browser.localStorage
import kotlinx.browser.window

private class LocalStorageStore : KeyValueStore {
    override fun getString(key: String): String? = localStorage.getItem(key)

    override fun putString(
        key: String,
        value: String,
    ) {
        localStorage.setItem(key, value)
    }
}

@Composable
internal actual fun rememberKeyValueStore(): KeyValueStore = remember { LocalStorageStore() }

// navigator.language is left alone by the override of navigator.languages in index.html.
internal actual fun systemLanguageTag(): String = window.navigator.language

internal actual val platformHasVibration: Boolean = false

private fun setCustomLocale(code: String) {
    js("window.__customLocale = code")
}

private val LocalAppLocale = staticCompositionLocalOf { window.navigator.language }

@Composable
internal actual fun provideAppLocale(code: String): ProvidedValue<*> {
    setCustomLocale(code)
    return LocalAppLocale.provides(code)
}

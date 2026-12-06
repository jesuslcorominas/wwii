package com.jesuslcorominas.wwii.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale
import java.util.prefs.Preferences

private class PreferencesStore : KeyValueStore {
    private val preferences = Preferences.userRoot().node("com/jesuslcorominas/wwii")

    override fun getString(key: String): String? = preferences.get(key, null)

    override fun putString(
        key: String,
        value: String,
    ) {
        preferences.put(key, value)
        preferences.flush()
    }
}

@Composable
internal actual fun rememberKeyValueStore(): KeyValueStore = remember { PreferencesStore() }

// user.language is read once by the JVM at start; Locale.setDefault does not change it.
internal actual fun systemLanguageTag(): String = System.getProperty("user.language") ?: Locale.getDefault().language

internal actual val platformHasVibration: Boolean = false

private val LocalAppLocale = staticCompositionLocalOf { Locale.getDefault().language }

@Composable
internal actual fun provideAppLocale(code: String): ProvidedValue<*> {
    Locale.setDefault(Locale.forLanguageTag(code))
    return LocalAppLocale.provides(code)
}

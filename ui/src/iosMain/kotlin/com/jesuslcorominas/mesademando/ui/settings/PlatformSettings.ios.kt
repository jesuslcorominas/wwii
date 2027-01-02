package com.jesuslcorominas.mesademando.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import platform.Foundation.NSGlobalDomain
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages

private const val APPLE_LANGUAGES = "AppleLanguages"

private class UserDefaultsStore : KeyValueStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun getString(key: String): String? = defaults.stringForKey(key)

    override fun putString(
        key: String,
        value: String,
    ) {
        defaults.setObject(value, key)
    }
}

@Composable
internal actual fun rememberKeyValueStore(): KeyValueStore = remember { UserDefaultsStore() }

// The app's own AppleLanguages (set by applyAppLocale) hides the device language from
// preferredLanguages, so the device one is read from the global domain first.
internal actual fun systemLanguageTag(): String {
    val global =
        NSUserDefaults.standardUserDefaults
            .persistentDomainForName(NSGlobalDomain)
            ?.get(APPLE_LANGUAGES) as? List<*>
    return (global?.firstOrNull() ?: NSLocale.preferredLanguages.firstOrNull()) as? String ?: ""
}

internal actual val platformHasVibration: Boolean = true

private val LocalAppLocale = staticCompositionLocalOf { NSLocale.preferredLanguages.firstOrNull() as? String ?: "" }

@Composable
internal actual fun provideAppLocale(code: String): ProvidedValue<*> = LocalAppLocale.provides(code)

@Composable
internal actual fun rememberAppLocaleApplier(): (String) -> Unit = ::applyAppLocale

/** Sets the language saved in the settings before the first composition. */
fun applyStoredAppLocale() {
    applyAppLocale(storedLanguageCode(UserDefaultsStore()))
}

// The Compose resources read NSLocale.preferredLanguages, which follows the app's own AppleLanguages.
private fun applyAppLocale(code: String) {
    NSUserDefaults.standardUserDefaults.setObject(listOf(code), APPLE_LANGUAGES)
}

package com.jesuslcorominas.mesademando.ui.settings

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

private const val PREFERENCES = "wwii"

private class SharedPreferencesStore(
    context: Context,
) : KeyValueStore {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun putString(
        key: String,
        value: String,
    ) {
        preferences.edit().putString(key, value).apply()
    }
}

@Composable
internal actual fun rememberKeyValueStore(): KeyValueStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { SharedPreferencesStore(context) }
}

internal actual fun systemLanguageTag(): String =
    Resources
        .getSystem()
        .configuration.locales
        .get(0)
        .toLanguageTag()

internal actual val platformHasVibration: Boolean = true

@Composable
internal actual fun provideAppLocale(code: String): ProvidedValue<*> {
    val configuration = Configuration(LocalConfiguration.current).apply { setLocale(Locale.forLanguageTag(code)) }
    return LocalConfiguration.provides(configuration)
}

@Composable
internal actual fun rememberAppLocaleApplier(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) { { code -> applyAppLocale(context, code) } }
}

/** Sets the language saved in the settings on [context] (the Activity), before its first composition. */
fun applyStoredAppLocale(context: Context) {
    applyAppLocale(context, storedLanguageCode(SharedPreferencesStore(context.applicationContext)))
}

// updateConfiguration is the only way to change the locale of a running Activity in place.
@Suppress("DEPRECATION")
private fun applyAppLocale(
    context: Context,
    code: String,
) {
    val locale = Locale.forLanguageTag(code)
    Locale.setDefault(locale)
    val resources = context.resources
    val configuration = Configuration(resources.configuration).apply { setLocale(locale) }
    resources.updateConfiguration(configuration, resources.displayMetrics)
}

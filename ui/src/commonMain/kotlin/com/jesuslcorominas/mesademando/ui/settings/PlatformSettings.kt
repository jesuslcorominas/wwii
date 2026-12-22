package com.jesuslcorominas.mesademando.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue

/** The persistent store of this platform, remembered for the composition. */
@Composable
internal expect fun rememberKeyValueStore(): KeyValueStore

/** Language of the device (`es`, `en-GB`…), read without the override of [rememberAppLocaleApplier]. */
internal expect fun systemLanguageTag(): String

/** Whether the device can vibrate; the vibration setting is shown only then. */
internal expect val platformHasVibration: Boolean

/**
 * The value that tells this composition that [code] is the language of its resources. Pure: the platform
 * reads the language that [rememberAppLocaleApplier] set.
 */
@Composable
internal expect fun provideAppLocale(code: String): ProvidedValue<*>

/**
 * Makes the platform read the language it is given: `Locale` on Android and desktop, `AppleLanguages` on
 * iOS, and a redefined `navigator.languages` on the web (see `webApp/.../index.html`). It changes the
 * platform, so it runs in an effect, never while composing; the launchers set the saved language before the
 * first composition (`applyStoredAppLocale`).
 */
@Composable
internal expect fun rememberAppLocaleApplier(): (String) -> Unit

/** The language the settings in [store] ask for: the one chosen, or the device's when they follow it. */
internal fun storedLanguageCode(store: KeyValueStore): String =
    SettingsRepository(store)
        .settings.value.language
        .effectiveCode(systemLanguageTag())

package com.jesuslcorominas.wwii.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue

/** The persistent store of this platform, remembered for the composition. */
@Composable
internal expect fun rememberKeyValueStore(): KeyValueStore

/** Language of the device (`es`, `en-GB`…), read without the override of [provideAppLocale]. */
internal expect fun systemLanguageTag(): String

/** Whether the device can vibrate; the vibration setting is shown only then. */
internal expect val platformHasVibration: Boolean

/**
 * Makes the Compose resources of this composition read [code]'s language: `Locale` on Android and desktop,
 * `AppleLanguages` on iOS, and a redefined `navigator.languages` on the web (see `webApp/.../index.html`).
 */
@Composable
internal expect fun provideAppLocale(code: String): ProvidedValue<*>

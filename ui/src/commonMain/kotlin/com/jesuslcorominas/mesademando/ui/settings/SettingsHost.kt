package com.jesuslcorominas.mesademando.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** How much the interface animates now; the board and the dialogs read it. */
val LocalAnimationLevel = staticCompositionLocalOf { AnimationLevel.FULL }

/** Whether the map adds a hatch to each side's tint; the board reads it. */
val LocalSideHatching = staticCompositionLocalOf { false }

/**
 * Code of the language the texts are in now; the names of the game data follow it. Outside [SettingsHost] there
 * is none, so the data keep their own names.
 */
internal val LocalLanguage = staticCompositionLocalOf { "" }

/** The settings of the app, to read and change them from any screen. */
internal val LocalSettings = staticCompositionLocalOf<SettingsRepository> { error("SettingsHost is not set") }

/** The system font scale times the text size of the settings. */
internal fun scaledFontScale(
    systemFontScale: Float,
    settings: AppSettings,
): Float = systemFontScale * settings.textScale

/**
 * Applies the settings to everything inside: language of the resources, text size, animation level and
 * side hatching. A change of language recomposes the whole content in the new one.
 */
@Composable
internal fun SettingsHost(
    repository: SettingsRepository,
    content: @Composable () -> Unit,
) {
    val settings by repository.settings.collectAsState()
    val systemTag = remember { systemLanguageTag() }
    val language = settings.language.effectiveCode(systemTag)
    // The launcher set the saved language before the first composition. A change made here reaches the
    // platform in the effect, after this composition: the content follows [applied], so it recomposes in the
    // new language once the platform reads it (one frame later).
    val applyLocale = rememberAppLocaleApplier()
    var applied by remember { mutableStateOf(language) }
    DisposableEffect(language) {
        applyLocale(language)
        applied = language
        onDispose {}
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        provideAppLocale(applied),
        LocalLanguage provides applied,
        LocalDensity provides Density(density.density, scaledFontScale(density.fontScale, settings)),
        LocalAnimationLevel provides settings.animations,
        LocalSideHatching provides settings.sideHatching,
        LocalSettings provides repository,
    ) {
        key(applied) { content() }
    }
}

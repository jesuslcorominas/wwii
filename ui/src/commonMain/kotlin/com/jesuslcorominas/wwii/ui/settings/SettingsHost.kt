package com.jesuslcorominas.wwii.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** How much the interface animates now; the board and the dialogs read it. */
val LocalAnimationLevel = staticCompositionLocalOf { AnimationLevel.FULL }

/** Whether the map adds a hatch to each side's tint; the board reads it. */
val LocalSideHatching = staticCompositionLocalOf { false }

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
    val density = LocalDensity.current
    CompositionLocalProvider(
        provideAppLocale(language),
        LocalDensity provides Density(density.density, scaledFontScale(density.fontScale, settings)),
        LocalAnimationLevel provides settings.animations,
        LocalSideHatching provides settings.sideHatching,
        LocalSettings provides repository,
    ) {
        key(language) { content() }
    }
}

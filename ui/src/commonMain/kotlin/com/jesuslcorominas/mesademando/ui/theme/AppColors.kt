package com.jesuslcorominas.mesademando.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Interface colors of `docs/diseno/tokens/tokens.json`, by token name. Only the ones the menus use;
 * the map colors belong to the board. A JVM test checks every value against the file.
 */
internal object AppColors {
    val tokens: Map<String, Color> =
        mapOf(
            "primary" to Color(0xFFD9A441),
            "on-primary" to Color(0xFF1A1408),
            "primary-container" to Color(0xFF3A2F17),
            "on-primary-container" to Color(0xFFF0C674),
            "secondary" to Color(0xFF9AA3AD),
            "on-secondary" to Color(0xFF12161C),
            "secondary-container" to Color(0xFF262E39),
            "on-secondary-container" to Color(0xFFE8E4D8),
            "tertiary" to Color(0xFFA7C1CB),
            "on-tertiary" to Color(0xFF12161C),
            "background" to Color(0xFF12161C),
            "on-background" to Color(0xFFE8E4D8),
            "surface" to Color(0xFF12161C),
            "surface-container-low" to Color(0xFF161B22),
            "surface-container" to Color(0xFF1C222B),
            "surface-container-high" to Color(0xFF262E39),
            "on-surface" to Color(0xFFE8E4D8),
            "on-surface-variant" to Color(0xFF9AA3AD),
            "outline" to Color(0xFF6B7683),
            "outline-variant" to Color(0xFF333D4A),
            "error" to Color(0xFFF2B8B5),
            "on-error" to Color(0xFF601410),
            "error-container" to Color(0xFF3B1F1E),
            "on-error-container" to Color(0xFFF2B8B5),
            "warning" to Color(0xFFF0C674),
            "scrim" to Color(0xFF000000),
            "veil" to Color(0xFF0D1116),
            "primary-pressed" to Color(0xFFC08D2F),
            "secondary-pressed" to Color(0xFF2F3845),
            "focus-ring" to Color(0xFFF0C674),
            "inverse-surface" to Color(0xFFE8E4D8),
            "inverse-on-surface" to Color(0xFF1A1408),
            "inverse-primary" to Color(0xFF7A5A12),
            "side-axis" to Color(0xFF2C3137),
            "side-axis-border" to Color(0xFF0F1215),
            "on-side-axis" to Color(0xFFF2EFE6),
            "side-western" to Color(0xFF3A6FB0),
            "side-western-border" to Color(0xFF1D3A63),
            "on-side-western" to Color(0xFFFFFFFF),
            "side-soviet" to Color(0xFFEA7550),
            "side-soviet-border" to Color(0xFF8A3219),
            "on-side-soviet" to Color(0xFF2B1A14),
            "side-neutral" to Color(0xFFEAD9A6),
            "side-neutral-border" to Color(0xFF7A6A3C),
            "on-side-neutral" to Color(0xFF2B2414),
        )

    operator fun get(token: String): Color = tokens.getValue(token)

    val primary get() = this["primary"]
    val onPrimary get() = this["on-primary"]
    val primaryPressed get() = this["primary-pressed"]
    val surfaceContainer get() = this["surface-container"]
    val surfaceContainerHigh get() = this["surface-container-high"]
    val onSurface get() = this["on-surface"]
    val onSurfaceVariant get() = this["on-surface-variant"]
    val outline get() = this["outline"]
    val outlineVariant get() = this["outline-variant"]
    val background get() = this["background"]
    val warning get() = this["warning"]

    /** The single dark Material 3 scheme of the app. */
    val scheme: ColorScheme =
        darkColorScheme(
            primary = this["primary"],
            onPrimary = this["on-primary"],
            primaryContainer = this["primary-container"],
            onPrimaryContainer = this["on-primary-container"],
            secondary = this["secondary"],
            onSecondary = this["on-secondary"],
            secondaryContainer = this["secondary-container"],
            onSecondaryContainer = this["on-secondary-container"],
            tertiary = this["tertiary"],
            onTertiary = this["on-tertiary"],
            background = this["background"],
            onBackground = this["on-background"],
            surface = this["surface"],
            onSurface = this["on-surface"],
            surfaceVariant = this["surface-container-high"],
            onSurfaceVariant = this["on-surface-variant"],
            surfaceContainerLowest = this["background"],
            surfaceContainerLow = this["surface-container-low"],
            surfaceContainer = this["surface-container"],
            surfaceContainerHigh = this["surface-container-high"],
            surfaceContainerHighest = this["surface-container-high"],
            outline = this["outline"],
            outlineVariant = this["outline-variant"],
            error = this["error"],
            onError = this["on-error"],
            errorContainer = this["error-container"],
            onErrorContainer = this["on-error-container"],
            scrim = this["scrim"],
            inverseSurface = this["inverse-surface"],
            inverseOnSurface = this["inverse-on-surface"],
            inversePrimary = this["inverse-primary"],
        )
}

package com.jesuslcorominas.mesademando.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalAppTextStyles = staticCompositionLocalOf<AppTextStyles> { error("WwiiTheme is not set") }

/** Theme of the app: dark Material 3 with the colors, type, radii and spacing of the design tokens. */
@Composable
fun WwiiTheme(content: @Composable () -> Unit) {
    val styles = rememberAppTextStyles()
    CompositionLocalProvider(LocalAppTextStyles provides styles) {
        MaterialTheme(
            colorScheme = AppColors.scheme,
            typography = styles.toMaterial(),
            shapes = AppRadii.shapes,
            content = content,
        )
    }
}

/** Access to the app's own styles inside [WwiiTheme]. */
internal object AppTheme {
    val type: AppTextStyles
        @Composable @ReadOnlyComposable
        get() = LocalAppTextStyles.current
}

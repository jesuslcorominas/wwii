package com.jesuslcorominas.mesademando.wwii.android

import androidx.activity.ComponentActivity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.core.view.WindowCompat
import com.jesuslcorominas.mesademando.ui.GameBrand

/**
 * The hexagon over the map. The window stays light, as the system start screen left it, for as long as the
 * map shows, also through a failed load; it turns dark when the map leaves, in the first frame of the menu.
 */
internal fun ComponentActivity.splashBrand(): GameBrand =
    GameBrand(
        mark = { painterResource(R.drawable.splash_mark) },
        background = {
            // enableEdgeToEdge goes back to its light icons on every change of configuration.
            DisposableEffect(LocalConfiguration.current) {
                useDarkBarIcons(true)
                onDispose { }
            }
            DisposableEffect(Unit) { onDispose { useDarkWindow() } }
            painterResource(R.drawable.splash_map)
        },
    )

/** The window of the menus and the game: light bar icons over the only theme of the app. */
internal fun ComponentActivity.useDarkWindow() {
    useDarkBarIcons(false)
    window.setBackgroundDrawableResource(R.color.app_background)
}

internal fun ComponentActivity.useDarkBarIcons(dark: Boolean) {
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = dark
        isAppearanceLightNavigationBars = dark
    }
}

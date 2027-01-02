package com.jesuslcorominas.mesademando.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter

/**
 * The images of the game a launcher ships, for the splash: its [mark], drawn in the centre, and the
 * [background] that fills the window behind it. Both are composed only while the splash shows, so the
 * images are not kept in memory during the game and a launcher can tie its window to them.
 */
class GameBrand(
    val mark: @Composable () -> Painter,
    val background: @Composable () -> Painter,
)

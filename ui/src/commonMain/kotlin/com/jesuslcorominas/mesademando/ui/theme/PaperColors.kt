package com.jesuslcorominas.mesademando.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Colors of a printed sheet, the same whatever the theme of the app. Everything written on [paper] keeps at
 * least the AA contrast.
 */
internal object PaperColors {
    val paper = Color(0xFFF1E7D0)
    val ink = Color(0xFF1C1812)

    /** For what is read after the rest: the date line and the shading of the drawings. */
    val fadedInk = Color(0xFF5A4E3B)
}

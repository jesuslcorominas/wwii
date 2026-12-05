package com.jesuslcorominas.wwii.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.jesuslcorominas.wwii.ui.board.SampleBoard

/**
 * Root composable shared by every launcher. With [measureOnStart] the board runs its measuring tour as
 * soon as it is ready (`docs/rendimiento-tablero.md`).
 */
@Composable
fun App(measureOnStart: Boolean = false) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize()) {
            SampleBoard(measureOnStart = measureOnStart)
        }
    }
}

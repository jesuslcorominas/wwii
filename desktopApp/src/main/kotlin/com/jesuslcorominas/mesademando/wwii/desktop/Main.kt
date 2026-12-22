package com.jesuslcorominas.wwii.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.jesuslcorominas.wwii.ui.App
import com.jesuslcorominas.wwii.ui.settings.applyStoredAppLocale

fun main() {
    applyStoredAppLocale()
    application {
        Window(onCloseRequest = ::exitApplication, title = "WWII") {
            App(measureOnStart = System.getenv("WWII_BENCHMARK") == "1")
        }
    }
}

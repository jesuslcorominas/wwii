package com.jesuslcorominas.mesademando.wwii.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.jesuslcorominas.mesademando.ui.App
import com.jesuslcorominas.mesademando.ui.settings.applyStoredAppLocale

fun main() {
    applyStoredAppLocale()
    application {
        Window(onCloseRequest = ::exitApplication, title = "Mesa de Mando: WWII") {
            App(measureOnStart = System.getenv("WWII_BENCHMARK") == "1")
        }
    }
}

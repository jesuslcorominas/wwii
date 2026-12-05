package com.jesuslcorominas.wwii.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.jesuslcorominas.wwii.ui.App

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val measure = locationSearch().split('&', '?').contains("benchmark")
    ComposeViewport { App(measureOnStart = measure) }
}

/** The query string of the page: `?benchmark` runs the board's measuring tour on start. */
private fun locationSearch(): String = js("window.location.search")

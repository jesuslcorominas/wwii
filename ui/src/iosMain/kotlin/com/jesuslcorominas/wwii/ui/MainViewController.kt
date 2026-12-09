package com.jesuslcorominas.wwii.ui

import androidx.compose.ui.window.ComposeUIViewController
import com.jesuslcorominas.wwii.ui.settings.applyStoredAppLocale
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

@Suppress("ktlint:standard:function-naming")
fun MainViewController(): UIViewController {
    applyStoredAppLocale()
    return ComposeUIViewController {
        App(measureOnStart = NSProcessInfo.processInfo.environment["WWII_BENCHMARK"] == "1")
    }
}

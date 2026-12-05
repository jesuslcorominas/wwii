package com.jesuslcorominas.wwii.ui

import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

@Suppress("ktlint:standard:function-naming")
fun MainViewController(): UIViewController =
    ComposeUIViewController {
        App(measureOnStart = NSProcessInfo.processInfo.environment["WWII_BENCHMARK"] == "1")
    }

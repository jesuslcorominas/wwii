package com.jesuslcorominas.mesademando.ui

import androidx.compose.ui.window.ComposeUIViewController
import com.jesuslcorominas.mesademando.services.AppServices
import com.jesuslcorominas.mesademando.ui.settings.applyStoredAppLocale
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

/** The app for iosApp, with the local services. Swift sees no Kotlin default argument, hence the overload. */
@Suppress("ktlint:standard:function-naming")
fun MainViewController(): UIViewController = MainViewController(AppServices.local())

/** The app for iosApp with the external [services] that iosApp chose. */
@Suppress("ktlint:standard:function-naming")
fun MainViewController(services: AppServices): UIViewController {
    applyStoredAppLocale()
    return ComposeUIViewController {
        App(
            measureOnStart = NSProcessInfo.processInfo.environment["WWII_BENCHMARK"] == "1",
            services = services,
        )
    }
}

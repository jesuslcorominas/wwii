package com.jesuslcorominas.mesademando.wwii.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jesuslcorominas.mesademando.ui.App
import com.jesuslcorominas.mesademando.ui.settings.applyStoredAppLocale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app has a single dark theme: light system bar icons whatever the system theme. Called only once:
        // the first style is the one it repeats on every change of configuration.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val measure = intent.getBooleanExtra(EXTRA_BENCHMARK, false)
        // The measuring tour goes straight to the board, with no splash to turn the window dark afterwards.
        if (measure) useDarkWindow() else useDarkBarIcons(true)
        applyStoredAppLocale(this)
        val brand = splashBrand()
        setContent { App(measureOnStart = measure, privacyPolicyUrl = PRIVACY_POLICY_URL, brand = brand) }
    }

    private companion object {
        // adb shell am start -n com.jesuslcorominas.mesademando.wwii/.android.MainActivity --ez benchmark true
        const val EXTRA_BENCHMARK = "benchmark"

        // Google Play asks for the policy inside the app too. It only covers the Android version.
        const val PRIVACY_POLICY_URL = "https://jesuslcorominas.github.io/wwii/privacidad.html"
    }
}

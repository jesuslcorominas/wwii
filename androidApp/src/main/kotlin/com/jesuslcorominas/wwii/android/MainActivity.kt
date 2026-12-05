package com.jesuslcorominas.wwii.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jesuslcorominas.wwii.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val measure = intent.getBooleanExtra(EXTRA_BENCHMARK, false)
        setContent { App(measureOnStart = measure) }
    }

    private companion object {
        // adb shell am start -n com.jesuslcorominas.wwii/.android.MainActivity --ez benchmark true
        const val EXTRA_BENCHMARK = "benchmark"
    }
}

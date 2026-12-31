package com.jesuslcorominas.mesademando.ui.board.play

import android.content.ContentResolver
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * «Remove animations» in the accessibility settings leaves the animator duration scale at 0. It is read again each
 * time the app comes back to the front, where the setting is changed.
 */
@Composable
internal actual fun systemReducesMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var reduces by remember(resolver) { mutableStateOf(resolver.animationsOff()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reduces = resolver.animationsOff() }
    return reduces
}

private fun ContentResolver.animationsOff(): Boolean =
    Settings.Global.getFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

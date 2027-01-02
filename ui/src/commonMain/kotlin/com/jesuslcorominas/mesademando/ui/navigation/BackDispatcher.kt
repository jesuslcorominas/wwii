package com.jesuslcorominas.mesademando.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType

/**
 * «Back» inside a destination, before the [Navigator] gets it: system back, gesture and `Esc` all come
 * here. The last enabled [BackInterceptor] registered takes it; with none, the navigator goes back. A
 * screen registers its interceptor before its content, so what is inside it (a selection on the board)
 * is asked first and the screen (opening the game menu) only after.
 */
class BackDispatcher {
    internal class Entry(
        enabled: Boolean,
        var onBack: () -> Unit,
    ) {
        var enabled by mutableStateOf(enabled)
    }

    private val entries = mutableStateListOf<Entry>()

    /** Whether some interceptor would take «back» now. */
    val intercepts: Boolean get() = entries.any { it.enabled }

    /** Gives «back» to the last enabled interceptor; false, doing nothing, when there is none. */
    fun dispatch(): Boolean {
        val entry = entries.lastOrNull { it.enabled } ?: return false
        entry.onBack()
        return true
    }

    internal fun add(entry: Entry) {
        entries.add(entry)
    }

    internal fun remove(entry: Entry) {
        entries.remove(entry)
    }
}

/** The [BackDispatcher] of the app. */
internal val LocalBackDispatcher = staticCompositionLocalOf { BackDispatcher() }

/** Takes «back» while [enabled] and in the composition, before the navigator ([BackDispatcher]). */
@Composable
internal fun BackInterceptor(
    enabled: Boolean = true,
    onBack: () -> Unit,
) {
    val dispatcher = LocalBackDispatcher.current
    val entry = remember { BackDispatcher.Entry(enabled, onBack) }
    SideEffect {
        entry.enabled = enabled
        entry.onBack = onBack
    }
    DisposableEffect(dispatcher, entry) {
        dispatcher.add(entry)
        onDispose { dispatcher.remove(entry) }
    }
}

/**
 * `Esc` as «back», for a key event of [key] and [type]: the release goes back through [goBack], and the
 * press is taken whenever [canGoBack], so the desktop window does not turn it into a second «back» of its
 * own. True when the event is taken.
 */
internal fun escapeAsBack(
    key: Key,
    type: KeyEventType,
    canGoBack: Boolean,
    goBack: () -> Boolean,
): Boolean =
    when {
        key != Key.Escape -> false
        type == KeyEventType.KeyDown -> canGoBack
        type == KeyEventType.KeyUp -> goBack()
        else -> false
    }

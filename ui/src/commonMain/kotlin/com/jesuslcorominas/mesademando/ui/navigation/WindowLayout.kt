package com.jesuslcorominas.mesademando.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Width class of the window (ADR 0007): the layout depends on it, never on the platform or the
 * orientation. Thresholds as in Material 3.
 */
enum class WindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
    ;

    companion object {
        val MEDIUM_FROM: Dp = 600.dp
        val EXPANDED_FROM: Dp = 840.dp

        fun of(width: Dp): WindowWidthClass =
            when {
                width < MEDIUM_FROM -> COMPACT
                width < EXPANDED_FROM -> MEDIUM
                else -> EXPANDED
            }
    }
}

/** Width class of the window the app is drawn in. */
val LocalWindowWidthClass = staticCompositionLocalOf { WindowWidthClass.COMPACT }

/**
 * Whether the short side of the window is compact: a phone, in either orientation. The menus are fixed
 * in portrait then; the width class alone would let them turn as soon as the phone lies sideways.
 */
internal val LocalPhoneSizedWindow = staticCompositionLocalOf { true }

/** Width of the menu column outside compact windows (ADR 0007: 480–600). */
internal val MENU_COLUMN_WIDTH: Dp = 560.dp

/** Works out the [WindowWidthClass] of the available width and provides it to [content]. */
@Composable
internal fun WindowWidthClassProvider(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalWindowWidthClass provides WindowWidthClass.of(maxWidth),
            LocalPhoneSizedWindow provides (
                WindowWidthClass.of(
                    minOf(maxWidth, maxHeight),
                ) == WindowWidthClass.COMPACT
            ),
        ) {
            content()
        }
    }
}

/**
 * Frame of every menu: the whole width in a compact window, a centred column of [MENU_COLUMN_WIDTH]
 * otherwise; fixed in portrait on phones unless [lockPortrait] is false (the game rotates).
 */
@Composable
internal fun MenuFrame(
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    lockPortrait: Boolean = true,
    content: @Composable () -> Unit,
) {
    val widthClass = LocalWindowWidthClass.current
    LockPortrait(enabled = lockPortrait && LocalPhoneSizedWindow.current)
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val column =
            if (widthClass == WindowWidthClass.COMPACT || wide) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxHeight().widthIn(max = MENU_COLUMN_WIDTH)
            }
        Box(column) { content() }
    }
}

/**
 * Keeps the screen in portrait while [enabled] (menus on phones, ADR 0007) and lets it rotate again
 * when it stops being so or leaves the composition. Nothing on desktop and web.
 */
@Composable
internal expect fun LockPortrait(enabled: Boolean)

package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.runtime.Composable
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel

/**
 * Whether the system asks for less motion: animations off on Android, «Reduce Motion» on iOS and
 * `prefers-reduced-motion` on the web. The desktop has no such setting.
 */
@Composable
internal expect fun systemReducesMotion(): Boolean

/** The level the dice roll with: none when the system asks for less motion, whatever the game's setting. */
@Composable
internal fun diceLevel(level: AnimationLevel): AnimationLevel =
    if (systemReducesMotion()) AnimationLevel.NONE else level

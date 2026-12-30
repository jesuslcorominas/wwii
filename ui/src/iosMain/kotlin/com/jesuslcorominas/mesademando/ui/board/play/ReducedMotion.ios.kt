package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.runtime.Composable
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

@Composable
internal actual fun systemReducesMotion(): Boolean = UIAccessibilityIsReduceMotionEnabled()

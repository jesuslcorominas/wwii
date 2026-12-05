package com.jesuslcorominas.wwii.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIInterfaceOrientationMask
import platform.UIKit.UIInterfaceOrientationMaskAllButUpsideDown
import platform.UIKit.UIInterfaceOrientationMaskPortrait
import platform.UIKit.UIWindowScene
import platform.UIKit.UIWindowSceneGeometryPreferencesIOS

/**
 * Orientations the app allows now. `iosApp`'s app delegate reads [portraitOnly] in
 * `application(_:supportedInterfaceOrientationsFor:)`.
 */
object OrientationPolicy {
    var portraitOnly: Boolean = false
        private set

    internal fun mask(): UIInterfaceOrientationMask =
        if (portraitOnly) UIInterfaceOrientationMaskPortrait else UIInterfaceOrientationMaskAllButUpsideDown

    internal fun update(portraitOnly: Boolean) {
        if (this.portraitOnly == portraitOnly) return
        this.portraitOnly = portraitOnly
        UIApplication.sharedApplication.connectedScenes.forEach { scene ->
            // The geometry request makes UIKit ask the app delegate for the orientations again.
            val windowScene = scene as? UIWindowScene ?: return@forEach
            windowScene.requestGeometryUpdateWithPreferences(
                UIWindowSceneGeometryPreferencesIOS(interfaceOrientations = mask()),
                errorHandler = null,
            )
        }
    }
}

@Composable
internal actual fun LockPortrait(enabled: Boolean) {
    DisposableEffect(enabled) {
        OrientationPolicy.update(enabled)
        onDispose { OrientationPolicy.update(false) }
    }
}

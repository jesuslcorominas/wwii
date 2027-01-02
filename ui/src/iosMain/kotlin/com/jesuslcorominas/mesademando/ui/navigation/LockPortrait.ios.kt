package com.jesuslcorominas.mesademando.ui.navigation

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
 * `application(_:supportedInterfaceOrientationsFor:)` and sets [onChange] to tell its view controllers
 * that the orientations changed (`setNeedsUpdateOfSupportedInterfaceOrientations`, which Kotlin/Native
 * does not expose).
 */
object OrientationPolicy {
    var portraitOnly: Boolean = false
        private set

    /** Called each time [portraitOnly] changes, before the geometry request. */
    var onChange: (() -> Unit)? = null

    internal fun mask(): UIInterfaceOrientationMask =
        if (portraitOnly) UIInterfaceOrientationMaskPortrait else UIInterfaceOrientationMaskAllButUpsideDown

    internal fun update(portraitOnly: Boolean) {
        if (this.portraitOnly == portraitOnly) return
        this.portraitOnly = portraitOnly
        onChange?.invoke()
        UIApplication.sharedApplication.connectedScenes.forEach { scene ->
            // The geometry request turns the screen to an allowed orientation when the current one is not.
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

package com.jesuslcorominas.mesademando.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsHost
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

private const val FRAME_NANOS = 100_000_000L
private const val FRAMES = 5

/** Composes [content] off screen in [language], with the theme and the settings of the app, and reads it with [read]. */
fun <T> composed(
    language: AppLanguage,
    widthDp: Int = 390,
    heightDp: Int = 1400,
    textScalePercent: Int = 100,
    content: @Composable () -> Unit,
    read: (ImageComposeScene) -> T,
): T {
    val settings =
        SettingsRepository(InMemoryKeyValueStore()).apply {
            update { it.copy(language = language, textScalePercent = textScalePercent) }
        }
    applyAppLocale(language.effectiveCode(""))
    return onScene(widthDp * 2, heightDp * 2, Density(2f), content = {
        SettingsHost(settings) { AppTheme { content() } }
    }) { scene ->
        scene.settle()
        read(scene)
    }
}

/**
 * Draws some frames more, for what a press changed to show. Each image is let go at once: its pixels are outside the
 * heap, so with nothing else to collect they would pile up, up to gigabytes in the tests of many looks.
 */
fun ImageComposeScene.settle() = repeat(FRAMES) { render(it * FRAME_NANOS).close() }

/** Keeps what the scene shows in [file], to look at. */
fun ImageComposeScene.save(file: File) {
    file.parentFile.mkdirs()
    val png =
        render(FRAMES * FRAME_NANOS).use { it.encodeToData(EncodedImageFormat.PNG) } ?: error("Could not encode $file")
    file.writeBytes(png.bytes)
}

package com.jesuslcorominas.mesademando.ui.menu

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import com.jesuslcorominas.mesademando.ui.AppContent
import com.jesuslcorominas.mesademando.ui.GameBrand
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.navigation.Destination
import com.jesuslcorominas.mesademando.ui.navigation.Navigator
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.save
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.InMemoryKeyValueStore
import com.jesuslcorominas.mesademando.ui.settings.SettingsRepository
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settle
import org.jetbrains.skia.Bitmap
import java.io.File
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The splash with the brand the launcher gives and without it, while it loads and when it fails. */
class SplashScreenTest {
    /** One flat colour, with the proportions of a real image. */
    private class Flat(
        private val color: Color,
        override val intrinsicSize: Size,
    ) : Painter() {
        override fun DrawScope.onDraw() = drawRect(color)
    }

    private class Labels(
        val language: AppLanguage,
        val loading: String,
        val error: String,
        val retry: String,
    )

    private class Window(
        val widthDp: Int,
        val heightDp: Int,
    )

    private val spanish =
        Labels(AppLanguage.SPANISH, "Cargando…", "No se han podido cargar los datos del juego.", "Reintentar")
    private val english =
        Labels(AppLanguage.ENGLISH, "Loading…", "The game data could not be loaded.", "Retry")
    private val phone = Window(360, 640)
    private val windows = listOf(phone, Window(640, 360), Window(800, 1280))

    private val brand =
        GameBrand(
            mark = { Flat(MARK, Size(760f, 860f)) },
            background = { Flat(MAP, Size(960f, 960f)) },
        )

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    @Test
    fun theBrandFillsTheWindowWithItsMarkInTheCentre() {
        for (window in windows) {
            splash(spanish, brand, window = window) { scene ->
                val pixels = scene.pixels()
                val mark = assertNotNull(pixels.boundsOf(MARK), "no mark")

                assertEquals(MAP.toArgb(), pixels.getColor(0, 0))
                assertEquals(MAP.toArgb(), pixels.getColor(pixels.width - 1, pixels.height - 1))
                assertTrue(abs(mark.center.x - pixels.width / 2f) <= 1f, "$mark")
                assertTrue(abs(mark.center.y - pixels.height / 2f) <= 1f, "$mark")
            }
        }
    }

    @Test
    fun withoutBrandTheSplashStillDrawsAndSaysItIsLoading() {
        for (labels in listOf(spanish, english)) {
            for (given in listOf(brand, null)) {
                splash(labels, given) { scene ->
                    assertEquals(listOf(labels.loading), scene.labels())
                    assertEquals(given != null, scene.pixels().boundsOf(MARK) != null)
                }
            }
        }
    }

    @Test
    fun aFailureOffersToRetryOncePerPress() {
        for (given in listOf(brand, null)) {
            var retries = 0
            splash(spanish, given, failed = true, onRetry = { retries++ }) { scene ->
                assertNotNull(scene.node(spanish.error))
                assertNull(scene.node(spanish.loading))
                assertNotNull(scene.node(spanish.retry)).click()

                assertEquals(1, retries)
            }
        }
    }

    @Test
    fun everythingFitsInEveryWindowWithTheLargestText() {
        for (labels in listOf(spanish, english)) {
            for (window in windows) {
                for (scale in listOf(100, 130)) {
                    for (given in listOf(brand, null)) {
                        splash(labels, given, failed = true, window = window, textScalePercent = scale) { scene ->
                            val name = "${labels.language}-${window.widthDp}x${window.heightDp}-$scale-${given != null}"
                            scene.save(File("build/reports/screenshots/splash-failed-$name.png"))
                            val error = scene.node(labels.error)!!.layoutBounds
                            val retry = scene.node(labels.retry)!!.layoutBounds

                            assertTrue(retry.top >= error.bottom, "$name: $error over $retry")
                            assertTrue(retry.bottom <= window.heightDp * DENSITY, "$name: $retry")
                            assertTrue(error.left >= 0 && error.right <= window.widthDp * DENSITY, "$name: $error")
                            if (given != null) {
                                val mark = assertNotNull(scene.pixels().boundsOf(MARK), "$name: no mark")
                                assertTrue(mark.top >= 0 && mark.bottom <= error.top, "$name: $mark over $error")
                                assertTrue(mark.height >= MIN_MARK_DP * DENSITY, "$name: $mark")
                            }
                        }
                    }
                }
            }
        }
    }

    /** The launcher undoes what it did to its window when these images leave: not before the menu. */
    @Test
    fun theBrandStaysThroughAFailureAndARetryUntilTheMenu() {
        var shown = 0
        var gone = 0
        val counted =
            GameBrand(
                mark = brand.mark,
                background = {
                    DisposableEffect(Unit) {
                        shown++
                        onDispose { gone++ }
                    }
                    brand.background()
                },
            )
        var failed by mutableStateOf(false)
        val navigator = Navigator(Destination.Splash)
        // AppContent brings its own settings, which would take the language of the system.
        val settings =
            SettingsRepository(InMemoryKeyValueStore()).apply {
                update { it.copy(language = AppLanguage.SPANISH) }
            }
        composed(
            AppLanguage.SPANISH,
            content = {
                AppContent(
                    settings,
                    navigator,
                    library = null,
                    loadFailed = failed,
                    onRetry = { failed = false },
                    brand = counted,
                )
            },
        ) { scene ->
            failed = true
            scene.settle()
            assertNotNull(scene.node(spanish.retry)).click()
            scene.settle()
            assertNotNull(scene.node(spanish.loading))
            assertEquals(1 to 0, shown to gone)

            navigator.splashFinished()
            scene.settle()
            assertEquals(1 to 1, shown to gone)
        }
    }

    private fun splash(
        labels: Labels,
        brand: GameBrand?,
        failed: Boolean = false,
        onRetry: () -> Unit = {},
        window: Window = phone,
        textScalePercent: Int = 100,
        check: (ImageComposeScene) -> Unit,
    ) = composed(
        labels.language,
        window.widthDp,
        window.heightDp,
        textScalePercent,
        content = { SplashScreen(brand, failed, onRetry) },
        read = check,
    )

    private fun ImageComposeScene.pixels(): Bitmap = Bitmap.makeFromImage(render(1_000_000_000L))

    /** Where [color] is, or null when nothing has it. */
    private fun Bitmap.boundsOf(color: Color): Rect? {
        val argb = color.toArgb()
        val points =
            (0 until height).flatMap { y -> (0 until width).filter { getColor(it, y) == argb }.map { it to y } }
        if (points.isEmpty()) return null
        return Rect(
            points.minOf { it.first }.toFloat(),
            points.minOf { it.second }.toFloat(),
            points.maxOf { it.first } + 1f,
            points.maxOf { it.second } + 1f,
        )
    }

    private companion object {
        const val DENSITY = 2
        const val MIN_MARK_DP = 80
        val MARK = Color(0xFFFF00FF)
        val MAP = Color(0xFF00FFFF)
    }
}

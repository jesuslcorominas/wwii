package com.jesuslcorominas.mesademando.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.jesuslcorominas.mesademando.ui.AppContent
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.navigation.Destination
import com.jesuslcorominas.mesademando.ui.navigation.Navigator
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The link of Settings to the privacy policy: only with a URL, and a browser that fails does no harm. */
class SettingsScreenTest {
    private val outputDir = File("build/reports/screenshots").apply { mkdirs() }

    /** Records what it is asked to open, and fails while [broken], as Android does without a browser. */
    private class FakeUriHandler(
        var broken: Boolean = false,
    ) : UriHandler {
        val opened = mutableListOf<String>()

        override fun openUri(uri: String) {
            opened += uri
            require(!broken) { "Can't open $uri." }
        }
    }

    private class Labels(
        val language: AppLanguage,
        val credits: String,
        val policy: String,
        val failure: String,
    )

    private val spanish =
        Labels(
            AppLanguage.SPANISH,
            "Créditos y licencias",
            "Política de privacidad",
            "No se ha podido abrir el navegador. La política está en: $URL",
        )
    private val english =
        Labels(
            AppLanguage.ENGLISH,
            "Credits and licenses",
            "Privacy policy",
            "The browser could not be opened. The policy is at: $URL",
        )

    @Test
    fun theLinkIsRightBelowTheCreditsInBothLanguages() {
        for (labels in listOf(spanish, english)) {
            screen(labels, URL) { scene, _ ->
                val credits = scene.row(labels.credits).layoutBounds
                val policy = scene.row(labels.policy).layoutBounds

                assertTrue(policy.top - credits.bottom in 0f..2f * DENSITY, "credits $credits, policy $policy")
            }
        }
    }

    @Test
    fun withoutAUrlThereIsNoLink() {
        screen(spanish, url = null) { scene, _ ->
            assertNotNull(scene.node(spanish.credits))
            assertNull(scene.node(spanish.policy))
        }
    }

    @Test
    fun theLinkIsAButtonBigEnoughToTouch() {
        screen(spanish, URL) { scene, _ ->
            val row = scene.row(spanish.policy)

            assertEquals(Role.Button, row.config.getOrNull(SemanticsProperties.Role))
            assertTrue(row.layoutBounds.height >= MIN_TOUCH_DP * DENSITY, "the row is ${row.layoutBounds}")
        }
    }

    @Test
    fun eachPressOpensThatAddressOnce() {
        screen(spanish, URL) { scene, browser ->
            scene.row(spanish.policy).click()
            assertEquals(listOf(URL), browser.opened)

            scene.row(spanish.policy).click()
            assertEquals(listOf(URL, URL), browser.opened)

            scene.draw()
            assertNull(scene.node(spanish.failure))
        }
    }

    @Test
    fun aFailureShowsTheAddressUntilTheBrowserOpens() {
        for (labels in listOf(spanish, english)) {
            screen(labels, URL, FakeUriHandler(broken = true)) { scene, browser ->
                scene.row(labels.policy).click()
                scene.draw()

                val notice = assertNotNull(scene.node(labels.failure), "${scene.labels()}")
                assertEquals(LiveRegionMode.Polite, notice.config.getOrNull(SemanticsProperties.LiveRegion))

                browser.broken = false
                scene.row(labels.policy).click()
                scene.draw()

                assertNull(scene.node(labels.failure))
            }
        }
    }

    /** The row is the last one: in a small phone the notice would be below the edge. */
    @Test
    fun theFailureScrollsIntoView() {
        val broken = FakeUriHandler(broken = true)
        screen(spanish, URL, broken, AppSettings.TEXT_SCALE_RANGE.last, SMALL_HEIGHT_DP) { scene, _ ->
            scene.row(spanish.policy).click()
            repeat(SCROLL_FRAMES) { scene.draw() }

            val notice = scene.row(spanish.failure)
            assertEquals(notice.layoutBounds, notice.boundsInRoot, "part of the notice is not visible")
            assertTrue(notice.layoutBounds.bottom <= SMALL_HEIGHT_DP * DENSITY, "${notice.layoutBounds}")
        }
    }

    @Test
    fun theAppGivesTheUrlToSettings() {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { it.copy(language = AppLanguage.SPANISH) }
        applyAppLocale(AppLanguage.SPANISH.effectiveCode(""))
        for (url in listOf(URL, null)) {
            onScene(WIDTH_DP * DENSITY, HEIGHT_DP * DENSITY, Density(DENSITY.toFloat()), content = {
                AppContent(settings, Navigator(Destination.Settings), library = null, privacyPolicyUrl = url)
            }) { scene ->
                scene.draw()
                scene.draw()

                assertEquals(url != null, scene.node(spanish.policy) != null, "with $url")
            }
        }
    }

    /** The end of Settings in the smallest phone with the largest text, to look at it. */
    @Test
    fun theLinkAndTheFailureRenderWithTheLargestText() {
        for (labels in listOf(spanish, english)) {
            for (broken in listOf(false, true)) {
                screen(labels, URL, FakeUriHandler(broken), AppSettings.TEXT_SCALE_RANGE.last) { scene, _ ->
                    if (broken) scene.row(labels.policy).click()
                    scene.draw()
                    val image = scene.draw()
                    val name = "settings-privacy-${labels.language.code}-${if (broken) "failed" else "link"}"
                    val png = image.encodeToData(EncodedImageFormat.PNG) ?: error("Could not encode $name")
                    outputDir.resolve("$name.png").writeBytes(png.bytes)
                }
            }
        }
    }

    private var frame = 0L

    private fun ImageComposeScene.draw() = render(++frame * FRAME_NANOS)

    private fun ImageComposeScene.row(label: String): SemanticsNode =
        assertNotNull(node(label), "$label in ${labels()}")

    private fun screen(
        labels: Labels,
        url: String?,
        browser: FakeUriHandler = FakeUriHandler(),
        textScalePercent: Int = 100,
        heightDp: Int = HEIGHT_DP,
        check: (ImageComposeScene, FakeUriHandler) -> Unit,
    ) {
        val settings = SettingsRepository(InMemoryKeyValueStore())
        settings.update { it.copy(language = labels.language, textScalePercent = textScalePercent) }
        applyAppLocale(labels.language.effectiveCode(""))
        onScene(WIDTH_DP * DENSITY, heightDp * DENSITY, Density(DENSITY.toFloat()), content = {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                SettingsHost(settings) {
                    AppTheme { SettingsScreen(onBack = {}, onCredits = {}, privacyPolicyUrl = url) }
                }
            }
        }) { scene ->
            scene.draw()
            scene.draw()
            check(scene, browser)
        }
    }

    private companion object {
        const val URL = "https://example.org/privacy.html"
        const val DENSITY = 2
        const val WIDTH_DP = 360

        // Tall enough for the whole list: nothing to scroll.
        const val HEIGHT_DP = 1800
        const val SMALL_HEIGHT_DP = 640
        const val MIN_TOUCH_DP = 48
        const val FRAME_NANOS = 16_000_000L
        const val SCROLL_FRAMES = 60
    }
}

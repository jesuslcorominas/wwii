package com.jesuslcorominas.mesademando.ui.game.hud

import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The bar of the portrait board cuts no text on a narrow phone, in the deployment and in play, whoever plays, at the
 * default and the largest text size.
 */
class PortraitHudTextsTest {
    private val session by lazy { NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 21) }
    private val playing by lazy {
        HudModel.of(session.context, AutoDeployment.start(session.context, seed = 21), session.sides, session.yourSides)
    }
    private val deploying by lazy {
        HudModel.of(session.context, session.initialState, session.sides, session.yourSides)
    }
    private val languages = listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)
    private val scales = listOf(AppSettings.DEFAULT_TEXT_SCALE, AppSettings.TEXT_SCALE_RANGE.last)

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    @Test
    fun noTextIsCutOnANarrowPhone() {
        val wrong =
            PHONES_DP.flatMap { width ->
                languages.flatMap { language -> scales.flatMap { cut(width, language, it) } }
            }

        assertEquals(emptyList(), wrong)
    }

    /** Where the bar does not fit, the test above would see it. */
    @Test
    fun aWindowTooNarrowCutsThem() {
        for (language in languages) {
            assertTrue(cut(TOO_NARROW_DP, language, scales.last()).isNotEmpty(), language.code)
        }
    }

    /** The texts cut with each side of the game active, played at the device and by the AI, deploying and in play. */
    private fun cut(
        widthDp: Int,
        language: AppLanguage,
        scale: Int,
    ): List<String> =
        listOf(deploying, playing).flatMap { hud ->
            session.sides.flatMap { side ->
                listOf(true, false).flatMap { yours ->
                    val model = hud.copy(activeSide = side, yours = yours)
                    composed(language, widthDp, HEIGHT_DP, scale, content = {
                        HudBar(model, compact = true, onCounters = {}, busy = !yours)
                    }) { scene ->
                        scene.cutTexts().map {
                            "$widthDp dp, ${language.code} $scale %, turn ${hud.turn}, $side, yours=$yours: $it"
                        }
                    }
                }
            }
        }

    private companion object {
        /** The narrowest phone we support, and the 390 × 844 dp of a common one. */
        val PHONES_DP = listOf(360, 390)
        const val TOO_NARROW_DP = 240
        const val HEIGHT_DP = 200
    }
}

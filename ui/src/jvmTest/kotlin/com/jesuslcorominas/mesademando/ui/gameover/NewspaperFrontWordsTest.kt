package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.brokenWords
import com.jesuslcorominas.mesademando.ui.components.Phrase
import com.jesuslcorominas.mesademando.ui.components.PhraseText
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.navigation.LocalWindowWidthClass
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.navigation.WindowWidthClass
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.brief_held
import com.jesuslcorominas.mesademando.ui.resources.brief_held_too
import com.jesuslcorominas.mesademando.ui.resources.brief_lost
import com.jesuslcorominas.mesademando.ui.resources.brief_taken
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The front page breaks no word and cuts no line, with any news, at any text size of Settings. */
class NewspaperFrontWordsTest {
    private val library = GameLibrary.of(TestData.documents())
    private val endings = TestData.endings(library)
    private val languages = listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)
    private val scales = AppSettings.TEXT_SCALE_RANGE step AppSettings.TEXT_SCALE_STEP
    private val reports =
        library.setups.flatMap(::news).distinctBy { listOf(it.outcome, it.story, it.period, it.briefs) } + briefs()

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    @Test
    fun noWordIsBrokenNorCut() {
        val wrong =
            listOf(PHONE_DP to WindowWidthClass.COMPACT, WIDE_DP to WindowWidthClass.EXPANDED)
                .flatMap { (width, widthClass) ->
                    languages.flatMap { language -> scales.flatMap { wrong(width, widthClass, language, it) } }
                }

        assertEquals(emptyList(), wrong)
    }

    /** Where the words do not fit, the test above would see it. */
    @Test
    fun aWindowTooNarrowBreaksThem() {
        for (language in languages) {
            val wrong = wrong(TOO_NARROW_DP, WindowWidthClass.COMPACT, language, scales.last)
            assertTrue(wrong.any { "|" in it }, language.code)
        }
    }

    /** Every front page, one below the other, in the frame and with the margins of the screen. */
    private fun wrong(
        widthDp: Int,
        widthClass: WindowWidthClass,
        language: AppLanguage,
        scale: Int,
    ): List<String> =
        composed(language, widthDp, HEIGHT_DP, scale, content = {
            CompositionLocalProvider(LocalWindowWidthClass provides widthClass) {
                MenuFrame {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = AppSpacing.md)) {
                        reports.forEach { NewspaperFront(it) }
                    }
                }
            }
        }) { scene ->
            val name = if (language == AppLanguage.SPANISH) "El Parte de Guerra" else "The War Report"
            assertEquals(reports.size, scene.labels().count { it == name })
            (scene.brokenWords() + scene.cutTexts()).distinct().map { "$widthDp dp, ${language.code} $scale %: $it" }
        }

    /** The front pages of [playable]: each result for one person and for several, each ending of the data and each date. */
    private fun news(playable: PlayableSetup): List<GameOverReport> {
        val alone = NewGameModel.initial(library, playable.setup.id)
        val news = endings.getValue(playable.setup.id)
        return listOf(alone, alone.selectSeat(playable.sides[1], Seat.Player(2))).flatMap { model ->
            val session = model.start(seed = 11)
            val results =
                Victory.coalitions(session.context).flatMap { winners ->
                    VictoryReason.entries.map { GameResult.Won(winners, it, 1) }
                } + GameResult.Drawn(1, DrawReason.CAMPAIGN_OVER)
            val reports =
                results.flatMap { result ->
                    val state = session.initialState.copy(result = result)
                    listOf(GameOverReport.of(session, state), GameOverReport.of(session, state, endings = news))
                }
            val stories =
                news.cases
                    .flatMap {
                        listOf(
                            it.won,
                            it.lost,
                        )
                    }.map { reports.first().copy(story = Story.Written(it)) }
            val dates =
                session.context.setup.calendar?.let { calendar ->
                    (1..TURNS).map { reports.first().copy(period = calendar.periodOf(it)) }
                }
            reports + stories + dates.orEmpty()
        }
    }

    /** Two short news side by side, with the longest names of cities of the maps and the names of every side. */
    private fun briefs(): List<GameOverReport> {
        val setup = library.setups.first()
        val session = NewGameModel.initial(library, setup.setup.id).start(seed = 11)
        val state = session.initialState.copy(result = GameResult.Drawn(1, DrawReason.CAMPAIGN_OVER))
        val report = GameOverReport.of(session, state)
        val coalitions =
            library.setups.flatMap {
                Victory.coalitions(NewGameModel.initial(library, it.setup.id).start(seed = 11).context)
            }
        val cities =
            library.setups
                .flatMap { playable -> playable.map.hexes.mapNotNull { it.city?.name } }
                .distinct()
                .sortedByDescending { name -> name.split(' ', '-').maxOf { it.length } }
                .take(CITIES)
        return cities.mapIndexed { index, city ->
            val fallen = if (index % 2 == 0) Res.plurals.brief_taken else Res.plurals.brief_lost
            val held = if (index % 2 == 0) Res.plurals.brief_held else Res.plurals.brief_held_too
            report.copy(
                briefs =
                    listOf(
                        Phrase(PhraseText.Counted(fallen, 1), names = listOf(city)),
                        Phrase(
                            PhraseText.Counted(held, 1),
                            of = coalitions[index % coalitions.size],
                            names = listOf(city),
                        ),
                    ),
            )
        }
    }

    private companion object {
        const val PHONE_DP = 360
        const val WIDE_DP = 840
        const val TOO_NARROW_DP = 280
        const val HEIGHT_DP = 800
        const val TURNS = 18

        /** Enough for the widest one to be among them: the letters are not all as wide. */
        const val CITIES = 20
    }
}

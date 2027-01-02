package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.victory.GoalStanding
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.core.victory.VictoryDetail
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.brokenWords
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** «More information» breaks no word, whoever wins and for whatever reason, at any text size of Settings. */
class GameOverDetailsWordsTest {
    private val library = TestData.library()
    private val languages = listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)
    private val scales = AppSettings.TEXT_SCALE_RANGE step AppSettings.TEXT_SCALE_STEP

    /** Each language with the names of the data in it. */
    private val reports =
        languages.associateWith { language ->
            val named = library.inLanguage(language.effectiveCode(""))
            named.setups.flatMap { reports(named, it) }
        }

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    @Test
    fun noWordIsBrokenNorCut() {
        val wrong =
            listOf(PHONE_DP, WIDE_DP).flatMap { width ->
                languages.flatMap { language -> scales.flatMap { wrong(width, language, it) } }
            }

        assertEquals(emptyList(), wrong)
    }

    /** Where the words do not fit, the test above would see it. */
    @Test
    fun aWindowTooNarrowBreaksThem() {
        for (language in languages) {
            assertTrue(wrong(TOO_NARROW_DP, language, scales.last).any { "|" in it }, language.code)
        }
    }

    private fun wrong(
        widthDp: Int,
        language: AppLanguage,
        scale: Int,
    ): List<String> {
        var report by mutableStateOf(reports.getValue(language).first())
        return composed(language, widthDp, TALL_DP, scale, content = { GameOverDetails(report) {} }) { scene ->
            reports
                .getValue(language)
                .flatMap {
                    report = it
                    // One frame to read the new report and another to lay it out.
                    repeat(2) { frame -> scene.render(frame.toLong()) }
                    // What is read is this report and not the one before.
                    assertTrue(scene.labels().any { label -> label.endsWith(" ${it.turn}") }, "turn ${it.turn}")
                    scene.brokenWords() + scene.cutTexts()
                }.distinct()
                .map { "$widthDp dp, ${language.code} $scale %: $it" }
        }
    }

    /**
     * Each coalition of [playable] as the winner, and a draw, each one with its own turn number to tell them
     * apart. The first one has every sentence a reason can have: they are the same whoever wins.
     */
    private fun reports(
        library: GameLibrary,
        playable: PlayableSetup,
    ): List<GameOverReport> {
        val session = NewGameModel.initial(library, playable.setup.id).start(seed = 11)
        val context = session.context
        val cities = playable.map.hexes.mapNotNull { it.city?.id }
        val coalitions = Victory.coalitions(context)
        val standings = coalitions.map { GoalStanding(it, held = 18, total = 28, minimum = 20) }
        val details =
            listOf(
                VictoryDetail.Surrender(context.catalog.nations.map { it.id }),
                VictoryDetail.Annihilation(coalitions.first()),
                VictoryDetail.ForceRatio(counters = 100, enemyCounters = 50),
                VictoryDetail.KeyCities(cities),
                VictoryDetail.EndGoal(standings.first()),
                VictoryDetail.CampaignOver(standings),
            ) + VictoryReason.entries.map { VictoryDetail.Simultaneous(it, standings) }
        val first = FIRST_TURN + library.setups.indexOf(playable) * VictoryReason.entries.size
        val won =
            VictoryReason.entries.mapIndexed { index, reason ->
                GameResult.Won(coalitions[index % coalitions.size], reason, first + index)
            }
        val results = won + GameResult.Drawn(DRAW_TURN + library.setups.indexOf(playable), DrawReason.CAMPAIGN_OVER)
        val summary = GameOverSummary.of(session, session.initialState.copy(result = won.first()), cities)
        val sentences =
            listOf(true, false).flatMap { youWon ->
                details.flatMap { gameOverReasons(summary.copy(detail = it, youWon = youWon), context) }
            }
        return results.mapIndexed { index, result ->
            val report = GameOverReport.of(session, session.initialState.copy(result = result))
            report.copy(reasons = if (index == 0) sentences.distinct() else emptyList())
        }
    }

    private companion object {
        const val PHONE_DP = 360
        const val WIDE_DP = 840
        const val TOO_NARROW_DP = 160
        const val TALL_DP = 800
        const val FIRST_TURN = 20
        const val DRAW_TURN = 80
    }
}

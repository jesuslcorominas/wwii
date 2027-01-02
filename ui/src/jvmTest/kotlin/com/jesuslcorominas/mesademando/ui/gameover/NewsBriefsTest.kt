package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.material3.Text
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.components.cityName
import com.jesuslcorominas.mesademando.ui.components.phraseText
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The short news of the front page, over the campaign with its cities in the hands each test needs. */
class NewsBriefsTest {
    private val session = NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 11)
    private val context = session.context
    private val yours = session.yourSides.toList()
    private val theirs = session.sides - session.yourSides
    private val objectives = Victory.objectiveCities(context, session.initialState).toList()

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun name(city: CityId) = context.map.cityName(city)

    /** The first objective cities whose names are short enough to go together. */
    private val short = objectives.filter { name(it).length <= 6 && !name(it).startsWith("I") }

    /** The game over with [holders] in their objective cities and nobody in the rest. */
    private fun briefs(
        winners: List<Side>?,
        holders: Map<CityId, Side>,
        taken: List<CityId> = emptyList(),
        language: AppLanguage = AppLanguage.SPANISH,
        endings: Endings? = null,
    ): List<String> {
        val initial = session.initialState
        val nationOf = { side: Side ->
            context.catalog.nations
                .first { initial.sideOfOrNull(it.id) == side }
                .id
        }
        val state =
            initial.copy(
                cityOwners =
                    initial.cityOwners + objectives.associateWith { nationOf(holders[it] ?: Side.NEUTRAL) },
                result =
                    winners?.let { GameResult.Won(it, VictoryReason.FORCE_RATIO, 7) }
                        ?: GameResult.Drawn(7, DrawReason.CAMPAIGN_OVER),
            )
        val phrases = GameOverReport.of(session, state, taken, endings).briefs
        return composed(language, content = { phrases.forEach { Text(phraseText(it)) } }) { it.labels() }
    }

    @Test
    fun theCitiesOfTheLastTurnAreTakenOrLostDependingOnWhoReads() {
        val (a, b) = short.take(2).sortedBy(::name)
        val (first, second) = name(a) to name(b)
        assertEquals(listOf("$first, tomada en los últimos combates."), briefs(yours, emptyMap(), listOf(a)))
        assertEquals(
            listOf("$first y $second, perdidas en los últimos combates."),
            briefs(theirs, emptyMap(), listOf(a, b)),
        )
        assertEquals(
            listOf("$first and $second, taken in the last of the fighting."),
            briefs(yours, emptyMap(), listOf(a, b), AppLanguage.ENGLISH),
        )
    }

    @Test
    fun whatTheLosersKeptNamesOnlyTheSidesThatHoldIt() {
        val (a, b) = short.take(2)
        assertEquals(
            listOf("Al callar las armas, ${name(a)} seguía en manos de la URSS."),
            briefs(listOf(Side.AXIS), mapOf(a to Side.USSR, b to Side.AXIS)),
        )
        assertEquals(
            listOf(
                "Al callar las armas, ${name(a)} y ${name(b)} seguían en manos " +
                    "de los Aliados occidentales y de la URSS.",
            ),
            briefs(listOf(Side.AXIS), mapOf(a to Side.USSR, b to Side.WESTERN_ALLIES)),
        )
    }

    /** News of [winner] that speak of the cities it [holds] and [lacks]. */
    private fun newsOf(
        winner: Side,
        holds: List<CityId> = emptyList(),
        lacks: List<CityId> = emptyList(),
    ): Endings {
        val story = listOf("es", "en").associateWith { EndingStory("headline", "body") }
        return Endings(context.setup.id, listOf(Endings.Case(winner, holds, lacks, story, story)), draw = null)
    }

    /** The city fell and was taken back in the last turn, so the log gives it as taken by the winners. */
    @Test
    fun aCityThatHoldsInTheStoryIsNotTakenNorLostBesideIt() {
        val (city, other) = short.take(2)
        for ((winners, word) in listOf(yours to "tomada", theirs to "perdida")) {
            val holders = mapOf(city to winners.first(), other to winners.first())
            val news = newsOf(winners.first(), holds = listOf(city))

            assertEquals(emptyList(), briefs(winners, holders, listOf(city), endings = news))
            assertEquals(
                listOf("${name(other)}, $word en los últimos combates."),
                briefs(winners, holders, listOf(city, other), endings = news),
            )
        }
    }

    @Test
    fun aCityTheStorySaysDidNotFallIsNotRepeated() {
        val (city, other) = short.take(2)
        val rival = theirs.first()
        val news = newsOf(yours.first(), lacks = listOf(city))

        assertEquals(emptyList(), briefs(yours, mapOf(city to rival), endings = news))
        val told = briefs(yours, mapOf(city to rival, other to rival), endings = news).single()
        assertTrue(name(other) in told && name(city) !in told, told)
    }

    @Test
    fun aDrawTellsWhatEachCoalitionKept() {
        val (a, b) = short.take(2)
        assertEquals(
            listOf(
                "Al callar las armas, ${name(a)} seguía en manos del Eje.",
                "${name(b)} permanecía en manos de la URSS.",
            ),
            briefs(null, mapOf(a to Side.AXIS, b to Side.USSR)),
        )
    }

    @Test
    fun thereAreNoMoreCitiesThanFitNorSentencesWithoutThem() {
        assertEquals(emptyList(), briefs(yours, emptyMap()))

        val long = objectives.sortedByDescending { name(it).length }.take(3)
        val told = briefs(yours, emptyMap(), long).single()
        assertEquals(2, long.count { name(it) in told }, told)
        val three = briefs(yours, emptyMap(), short.take(3)).single()
        assertTrue(short.take(3).all { name(it) in three }, three)
    }
}

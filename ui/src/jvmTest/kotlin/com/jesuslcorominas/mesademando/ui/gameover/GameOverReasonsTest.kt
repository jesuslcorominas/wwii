package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.victory.GoalStanding
import com.jesuslcorominas.mesademando.core.victory.VictoryDetail
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.components.phraseText
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the end of the game says, for each way it can end, on invented details. */
class GameOverReasonsTest {
    private val library = GameLibrary.of(TestData.documents())
    private val session = NewGameModel.initial(library).start(seed = 11)
    private val hotseat =
        NewGameModel.initial(library).selectSeat(session.sides[1], Seat.Player(2)).start(seed = 11)
    private val context = session.context
    private val yours = Victors(session.yourSides.toList())
    private val theirs = Victors(session.sides - session.yourSides)
    private val cities =
        context.map.hexes
            .mapNotNull { it.city }
            .take(2)

    // Names that take the usual «y» in a Spanish list.
    private val nations =
        context.catalog.nations
            .filterNot { it.name.startsWith("I") }
            .take(2)

    private class Victors(
        val sides: List<Side>,
    )

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun summary(
        winners: Victors?,
        detail: VictoryDetail?,
        taken: List<CityId> = emptyList(),
        of: GameSession = session,
    ): GameOverSummary =
        GameOverSummary
            .of(of, of.initialState.copy(result = resultOf(winners)), taken)
            .copy(detail = detail)

    private fun told(
        summary: GameOverSummary,
        language: AppLanguage = AppLanguage.SPANISH,
    ): List<String> =
        composed(language, content = {
            Column { gameOverReasons(summary, context).forEach { Text(phraseText(it)) } }
        }) { it.labels() }

    /** [detail] told to whoever won, to whoever lost, and in English to whoever won. */
    private fun assertTold(
        detail: VictoryDetail,
        won: String,
        lost: String,
        english: String,
        toHotseat: String = won,
    ) {
        assertEquals(listOf(won), told(summary(yours, detail)))
        assertEquals(listOf(lost), told(summary(theirs, detail)))
        assertEquals(
            listOf(toHotseat),
            told(summary(theirs, detail, of = hotseat)),
            "a hotseat game tells it from the winners",
        )
        assertEquals(listOf(english), told(summary(yours, detail), AppLanguage.ENGLISH))
    }

    @Test
    fun aSurrenderNamesThePowers() {
        val (a, b) = nations.map { it.name }
        assertTold(
            VictoryDetail.Surrender(nations.map { it.id }),
            won = "El enemigo se rinde en el turno 7. Potencias conquistadas: $a y $b.",
            lost = "La rendición llega en el turno 7. Potencias conquistadas: $a y $b.",
            english = "The enemy surrenders on turn 7. Powers conquered: $a and $b.",
        )
    }

    @Test
    fun anAnnihilationTellsTheTurn() =
        assertTold(
            VictoryDetail.Annihilation(listOf(Side.AXIS)),
            won = "Turno 7: al enemigo no le queda una sola ficha en el mapa ni refuerzos en camino.",
            lost = "Turno 7: a tu bando no le queda una sola ficha en el mapa ni refuerzos en camino.",
            english = "Turn 7: the enemy has not one counter left on the map, and no reinforcements on the way.",
        )

    @Test
    fun aForceRatioGivesTheCountersOfWhoeverItSpeaksOfFirst() =
        assertTold(
            VictoryDetail.ForceRatio(counters = 40, enemyCounters = 9),
            won = "El frente enemigo se derrumba en el turno 7: 40 fichas contra 9.",
            lost = "Tu frente se derrumba en el turno 7: 9 fichas contra 40.",
            english = "The enemy front collapses on turn 7: 40 counters against 9.",
        )

    @Test
    fun aSingleCounterIsToldInTheSingular() {
        val detail = VictoryDetail.ForceRatio(counters = 3, enemyCounters = 1)
        val alone = VictoryDetail.ForceRatio(counters = 1, enemyCounters = 1)

        assertEquals("Tu frente se derrumba en el turno 7: 1 ficha contra 3.", told(summary(theirs, detail)).single())
        assertEquals(
            "Your front collapses on turn 7: 1 counter against 3.",
            told(summary(theirs, detail), AppLanguage.ENGLISH).single(),
        )
        assertEquals(
            "El frente enemigo se derrumba en el turno 7: 1 ficha contra 1.",
            told(summary(yours, alone)).single(),
        )
    }

    @Test
    fun aDrawByGoalsGivesTheFiguresOfEachCoalition() {
        val detail =
            VictoryDetail.Simultaneous(
                VictoryReason.HOLD_CITIES_AT_END,
                listOf(
                    GoalStanding(listOf(Side.AXIS), held = 4, total = 8, minimum = 3),
                    GoalStanding(listOf(Side.WESTERN_ALLIES, Side.USSR), held = 4, total = 8, minimum = 4),
                ),
            )

        assertEquals(
            listOf("Eje: 4 de 8 ciudades, meta 3.", "Aliados occidentales y URSS: 4 de 8 ciudades, meta 4."),
            told(summary(null, detail)).drop(1),
        )
    }

    @Test
    fun keyCitiesAreNamed() {
        val (a, b) = cities.map { it.name }
        assertTold(
            VictoryDetail.KeyCities(cities.map { it.id }),
            won = "Todas las ciudades clave están en manos del Eje al cerrar el turno 7: $a y $b.",
            lost =
                "Todas las ciudades clave están en manos de los Aliados occidentales y de la URSS " +
                    "al cerrar el turno 7: $a y $b.",
            english = "All the key cities are in the hands of the Axis as turn 7 ends: $a and $b.",
            toHotseat =
                "Todas las ciudades clave están en manos de los Aliados occidentales y de la URSS " +
                    "al cerrar el turno 7: $a y $b.",
        )
    }

    @Test
    fun anEndGoalGivesTheCitiesAndTheGoal() =
        assertTold(
            VictoryDetail.EndGoal(GoalStanding(listOf(Side.AXIS), held = 6, total = 8, minimum = 5)),
            won = "Objetivos del alto mando cumplidos en el turno 7: 6 de las 8 ciudades objetivo, con una meta de 5.",
            lost =
                "Objetivos del alto mando enemigo cumplidos en el turno 7: " +
                    "6 de las 8 ciudades objetivo, con una meta de 5.",
            english =
                "High command's objectives met on turn 7: 6 of the 8 objective cities, with a goal of 5.",
        )

    @Test
    fun aDrawTellsHowEachCoalitionStood() {
        val detail =
            VictoryDetail.CampaignOver(
                listOf(
                    GoalStanding(listOf(Side.AXIS), held = 3, total = 8, minimum = 4),
                    GoalStanding(listOf(Side.WESTERN_ALLIES, Side.USSR), held = 5, total = 8, minimum = 6),
                ),
            )
        assertEquals(
            listOf(
                "El turno 7 se cierra sin vencedor.",
                "Eje: 3 de 8 ciudades, meta 4.",
                "Aliados occidentales y URSS: 5 de 8 ciudades, meta 6.",
            ),
            told(summary(null, detail)),
        )
        assertEquals("Turn 7 closes with no victor.", told(summary(null, detail), AppLanguage.ENGLISH).first())
        assertEquals(
            listOf("El turno 7 se cierra sin vencedor."),
            told(summary(null, VictoryDetail.CampaignOver(emptyList()))),
        )
    }

    @Test
    fun aSimultaneousVictoryNamesTheCondition() {
        fun spanish(reason: VictoryReason) = told(summary(null, VictoryDetail.Simultaneous(reason))).single()
        val start = "Las dos coaliciones llegan a la vez al mismo objetivo en el turno 7:"
        assertEquals("$start la rendición del enemigo.", spanish(VictoryReason.SURRENDER))
        assertEquals("$start las ciudades clave.", spanish(VictoryReason.HOLD_ALL_CITIES))
        assertEquals("$start la meta de ciudades.", spanish(VictoryReason.HOLD_CITIES_AT_END))
    }

    @Test
    fun theCitiesTakenInTheLastTurnAreToldOnlyWhenThereAreSome() {
        val (a, b) = cities.map { it.name }
        val detail = VictoryDetail.Annihilation(listOf(Side.AXIS))

        assertEquals("Tomadas en el último turno: $a y $b.", told(summary(yours, detail, cities.map { it.id })).last())
        assertEquals(1, told(summary(yours, detail)).size)
    }

    private fun screen(
        winners: Victors?,
        of: GameSession = session,
        language: AppLanguage = AppLanguage.SPANISH,
    ): List<String> {
        val state = of.initialState.copy(result = resultOf(winners))
        return composed(language, content = {
            GameOverScreen(of, state, takenLastTurn = emptyList(), endings = null, onNewGame = {}, onMenu = {})
        }) { it.labels() }
    }

    private fun resultOf(winners: Victors?): GameResult =
        winners?.let { GameResult.Won(it.sides, VictoryReason.SURRENDER, 7) }
            ?: GameResult.Drawn(7, DrawReason.CAMPAIGN_OVER)

    @Test
    fun theTitleIsAVictoryADefeatOrADraw() {
        assertTrue("VICTORIA" in screen(yours))
        assertTrue("DERROTA" in screen(theirs))
        assertTrue("TABLAS" in screen(null))
        assertTrue("DEFEAT" in screen(theirs, language = AppLanguage.ENGLISH))
    }

    @Test
    fun onlyAHotseatGameNamesTheWinners() {
        val names = "Aliados occidentales y URSS"
        val texts = screen(theirs, of = hotseat)
        assertTrue("VICTORIA" in texts && names in texts)
        assertFalse(names in screen(theirs))
    }
}

package com.jesuslcorominas.mesademando.ui.components

import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.node
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settle
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** «How to win» in words, one test per kind of condition, on invented goals over the real map. */
class VictoryGoalsTextTest {
    private val map =
        GameLibrary
            .of(TestData.documents())
            .setups
            .first()
            .map
    private val cities =
        map.hexes
            .mapNotNull { it.city }
            .sortedBy { it.name }
            .take(3)
    private val ids: List<CityId> = cities.map { it.id }
    private val axis = listOf(Side.AXIS)
    private val allies = listOf(Side.WESTERN_ALLIES, Side.USSR)

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun goals(
        keyCities: List<List<CityId>> = emptyList(),
        endGoals: List<VictoryGoals.EndGoal> = emptyList(),
        afterLastTurn: AfterLastTurn = AfterLastTurn.DRAW,
    ) = VictoryGoals(forceRatio = 7, keyCities, endGoals, lastTurn = 9, afterLastTurn)

    private fun goal(
        minimum: Int,
        vararg coalitions: List<Side>,
        of: List<CityId> = ids,
    ) = VictoryGoals.EndGoal(coalitions.toList().ifEmpty { null }, minimum, of)

    private fun written(
        goals: VictoryGoals,
        language: AppLanguage = AppLanguage.SPANISH,
    ): List<String> =
        composed(language, content = { VictoryGoalsText(goals, map) }) { scene -> scene.labels().filter { it != "•" } }

    @Test
    fun withoutCityConditionsItNeverSpeaksOfCities() {
        assertEquals(
            listOf(
                "Victoria inmediata, al cerrar cualquier turno:",
                "Rendición: conquistar todas las grandes potencias enemigas.",
                "Aniquilación: dejar al enemigo sin fichas en juego ni por llegar.",
                "Superioridad: tener al menos 7 veces las fichas en juego del enemigo.",
                "Tablas si el turno 9 acaba sin vencedor, o si las dos coaliciones cumplen a la vez la misma condición.",
            ),
            written(goals()),
        )
        assertEquals(
            listOf(
                "Immediate victory, at the end of any turn:",
                "Surrender: conquer every major enemy power.",
                "Annihilation: leave the enemy with no counters in play and none to come.",
                "Superiority: have at least 7 times the enemy's counters in play.",
                "Draw if turn 9 ends with no victor, or if both coalitions meet the same condition at once.",
            ),
            written(goals(), AppLanguage.ENGLISH),
        )
    }

    @Test
    fun keyCitiesAreAllNamed() {
        val (a, b, c) = cities.map { it.name }
        val goals = goals(keyCities = listOf(ids))

        assertTrue("Ciudades clave: controlar a la vez $a, $b y $c." in written(goals))
        assertTrue("Key cities: hold $a, $b and $c at the same time." in written(goals, AppLanguage.ENGLISH))
    }

    @Test
    fun aGoalForAnyCoalitionIsOneLine() {
        val goals = goals(endGoals = listOf(goal(2)))

        assertEquals(
            listOf(
                "Al acabar el turno 9:",
                "Vence la coalición que controle al menos 2 de las 3 ciudades objetivo.",
                "Ver ciudades",
                "Tablas si nadie lo consigue, o si las dos coaliciones cumplen a la vez la misma condición.",
            ),
            written(goals).drop(4),
        )
        assertEquals(
            listOf(
                "When turn 9 ends:",
                "The coalition holding at least 2 of the 3 objective cities wins.",
                "Show cities",
                "Draw if nobody manages it, or if both coalitions meet the same condition at once.",
            ),
            written(goals, AppLanguage.ENGLISH).drop(4),
        )
    }

    @Test
    fun eachCoalitionHasItsOwnFigureAndTheySharetheList() {
        // The second goal counts the same cities in another order: the list is still one.
        val goals = goals(endGoals = listOf(goal(1, axis), goal(3, allies, of = ids.reversed())))

        assertEquals(
            listOf(
                "Al acabar el turno 9, cada coalición tiene su meta:",
                "Eje: 1 de las 3 ciudades objetivo.",
                "Aliados occidentales y URSS: 3 de las 3 ciudades objetivo.",
                "Ver ciudades",
            ),
            written(goals).drop(4).dropLast(1),
        )
    }

    @Test
    fun aGoalOfOneCoalitionDoesNotSayThatEachHasOne() {
        assertTrue("Al acabar el turno 9:" in written(goals(endGoals = listOf(goal(1, axis)))))
    }

    @Test
    fun goalsOverDifferentCitiesHaveTheirOwnLists() {
        val goals = goals(endGoals = listOf(goal(1, axis), goal(1, allies, of = ids.take(2))))

        assertEquals(2, written(goals).count { it == "Ver ciudades" })
    }

    @Test
    fun keepPlayingChangesTheMomentAndTheEnd() {
        val goals = goals(endGoals = listOf(goal(2)), afterLastTurn = AfterLastTurn.KEEP_PLAYING)
        val ending = "la guerra sigue turno a turno hasta que alguien venza. Tablas solo si las dos coaliciones"
        val texts = written(goals)

        assertTrue("Desde el turno 9, al cerrar cada turno:" in texts)
        assertTrue(texts.last().startsWith("Si nadie lo consigue, $ending"))
        val alone = written(goals(afterLastTurn = AfterLastTurn.KEEP_PLAYING))
        assertTrue(alone.last().startsWith("Si el turno 9 acaba sin vencedor, $ending"))
    }

    @Test
    fun theCitiesUnfoldAndFold() {
        val (a, b, c) = cities.map { it.name }
        composed(AppLanguage.SPANISH, content = { VictoryGoalsText(goals(endGoals = listOf(goal(2))), map) }) { scene ->
            assertFalse("$a, $b y $c" in scene.labels())
            scene.node("Ver ciudades")!!.click()
            scene.settle()
            assertTrue("$a, $b y $c" in scene.labels())
            scene.node("Ocultar ciudades")!!.click()
            scene.settle()
            assertFalse("$a, $b y $c" in scene.labels())
        }
    }
}

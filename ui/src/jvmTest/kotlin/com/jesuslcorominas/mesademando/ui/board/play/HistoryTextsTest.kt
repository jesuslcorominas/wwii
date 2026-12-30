package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.material3.Text
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** How the history tells each line, in both languages, with the names of the data and none in the code. */
class HistoryTextsTest {
    private val context = NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 1).context
    private val nation = context.catalog.nations[0]
    private val enemy = context.catalog.nations[1]
    private val land =
        context.catalog.counters
            .first { it.nation == nation.id && it.type == CounterType.LAND }
            .id
    private val naval =
        context.catalog.counters
            .first { it.type == CounterType.NAVAL }
            .id
    private val cities = context.map.hexes.filter { it.city != null }
    private val from = cities[0]
    private val to = cities[1]

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun told(
        line: HistoryLine,
        language: AppLanguage = AppLanguage.SPANISH,
    ): String = composed(language, content = { Text(historyLineText(context, line)) }) { it.labels().single() }

    @Test
    fun aMoveSaysWhoWentWhereAndHow() {
        val line = HistoryLine.Moved(0, land, CounterType.LAND, from.coord, listOf(to.coord))
        val (a, b) = from.city!!.name to to.city!!.name

        assertEquals("Una ficha terrestre de ${nation.name} va por tierra de $a a $b.", told(line))
        assertEquals("One land counter of ${nation.name} goes by land from $a to $b.", told(line, AppLanguage.ENGLISH))
    }

    @Test
    fun goingAboardNamesTheKindOfTransport() {
        val line = HistoryLine.Embarked(0, land, naval, CounterType.NAVAL, from.coord, emptyList())

        assertEquals(
            "Una ficha terrestre de ${nation.name} embarca en un transporte naval en ${from.city!!.name}.",
            told(line),
        )
    }

    @Test
    fun aCombatTellsTheResultTheDiceTheLossesAndTheRetreats() {
        val enemyCounter =
            context.catalog.counters
                .first { it.nation == enemy.id }
                .id
        val line =
            HistoryLine.Combat(
                action = 0,
                battle = BattleKind.SURFACE,
                targets = listOf(to.coord),
                attackers = listOf(land),
                defenders = listOf(enemyCounter),
                attackerNations = listOf(nation.id),
                defenderNations = listOf(enemy.id),
                rounds =
                    listOf(
                        CombatRound(listOf(3), listOf(3), listOf(3), listOf(3)),
                        CombatRound(listOf(6), listOf(2), listOf(6), listOf(2)),
                    ),
                winner = CombatWinner.ATTACKER,
                lost = listOf(Loss(enemyCounter, to.coord)),
            )

        assertEquals(
            "Victoria de ${nation.name} sobre ${enemy.name} en ${to.city!!.name}. Tiradas: 3 contra 3 y 6 contra 2. 1 baja.",
            told(line),
        )
        assertEquals(
            "Victory for ${nation.name} over ${enemy.name} at ${to.city!!.name}. Rolls: 3 against 3 and 6 against 2. 1 loss.",
            told(line, AppLanguage.ENGLISH),
        )
    }
}

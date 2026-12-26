package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.material3.Text
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.VictoryReason
import com.jesuslcorominas.mesademando.core.nation.Side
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

/** How the log tells the combats and the end of the game. */
class LogTextsTest {
    private val context = NewGameModel.initial(GameLibrary.of(TestData.documents())).start(seed = 1).context
    private val attacker = context.catalog.nations[0]
    private val defender = context.catalog.nations[1]
    private val hex = context.map.hexes.first { it.city != null }
    private val place = hex.city!!.name

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun told(
        entry: LogEntry,
        language: AppLanguage = AppLanguage.SPANISH,
    ): String = composed(language, content = { Text(entryText(context, entry)) }) { it.labels().single() }

    private fun combat(winner: CombatWinner?) =
        LogEntry.Combat(listOf(attacker.id), listOf(defender.id), listOf(hex.coord), winner)

    @Test
    fun aCombatNamesWhoBeatsWhom() {
        val (a, b) = attacker.name to defender.name
        assertEquals("Victoria de $a sobre $b en $place.", told(combat(CombatWinner.ATTACKER)))
        assertEquals("Ataque de $a rechazado por $b en $place.", told(combat(CombatWinner.DEFENDER)))
        assertEquals("Ataque de $a a $b en $place: nadie cede.", told(combat(null)))
        assertEquals("Victory for $a over $b at $place.", told(combat(CombatWinner.ATTACKER), AppLanguage.ENGLISH))
    }

    @Test
    fun aLossAndARetreatNameTheCounterAndThePlace() {
        val counter =
            context.catalog.counters
                .first { it.nation == attacker.id }
                .id
        val lost = told(LogEntry.CounterLost(counter, hex.coord))
        val retreated = told(LogEntry.CounterRetreated(counter, hex.coord))

        assertEquals("Baja en $place: una ficha terrestre de ${attacker.name}.", lost)
        assertEquals("Una ficha terrestre de ${attacker.name} se repliega a $place.", retreated)
    }

    @Test
    fun theEndOfTheGameNamesTheWinnersOrTheDraw() {
        val won = GameResult.Won(listOf(Side.WESTERN_ALLIES, Side.USSR), VictoryReason.SURRENDER, 3)
        val drawn = GameResult.Drawn(3, DrawReason.CAMPAIGN_OVER)

        assertEquals("Victoria de los Aliados occidentales y de la URSS.", told(LogEntry.GameOver(won)))
        assertEquals("Tablas: callan las armas sin vencedor.", told(LogEntry.GameOver(drawn)))
    }
}

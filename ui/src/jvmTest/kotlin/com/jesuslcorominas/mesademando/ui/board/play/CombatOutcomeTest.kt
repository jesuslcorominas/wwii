package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.material3.Text
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.Battle
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.Fighter
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_eliminated_enemy
import com.jesuslcorominas.mesademando.ui.resources.combat_eliminated_own
import com.jesuslcorominas.mesademando.ui.resources.combat_retreated_enemy
import com.jesuslcorominas.mesademando.ui.resources.combat_retreated_own
import com.jesuslcorominas.mesademando.ui.resources.combat_stand_eliminated
import com.jesuslcorominas.mesademando.ui.resources.combat_stand_retreated
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import org.jetbrains.compose.resources.StringResource
import kotlin.test.Test
import kotlin.test.assertEquals

/** The result of a combat told from its events, each counter once. */
class CombatOutcomeTest {
    private val first = CounterId("first-loser")
    private val second = CounterId("second-loser")
    private val bystander = CounterId("bystander")
    private val defender = CounterId("defender")

    private fun fighter(
        id: CounterId,
        hex: HexCoord,
    ) = Fighter(id, CounterType.LAND, hex, factor = 2)

    private val battle =
        Battle(
            BattleKind.SURFACE,
            attackers = listOf(fighter(first, HexCoord(0, 0)), fighter(second, HexCoord(1, 0))),
            defenders = listOf(fighter(defender, HexCoord(1, 1))),
        )

    @Test
    fun aLoserARetreatWentThroughIsToldOnceAsRetreated() {
        // The first loser retreats through the hex of the second, which fails to hold and retreats, and then
        // retreats again as a loser of its own; a counter outside the combat holds its hex.
        val events =
            listOf(
                CombatEvent.CounterRetreated(first, HexCoord(0, 0), HexCoord(2, 0)),
                CombatEvent.StandCheck(second, face = 6, held = false),
                CombatEvent.CounterRetreated(second, HexCoord(1, 0), HexCoord(2, -1)),
                CombatEvent.StandCheck(bystander, face = 1, held = true),
                CombatEvent.CounterRetreated(second, HexCoord(2, -1), HexCoord(3, -1)),
            )

        val outcome = CombatPanelModel.Outcome.of(CombatResult(battle, events))

        assertEquals(listOf(first, second), outcome.attackersRetreated)
        assertEquals(listOf(bystander), outcome.standChecks.map { it.counter })
    }

    @Test
    fun aLoserRetreatedByAStandCheckAndThenEliminatedIsToldOnceAsEliminated() {
        // The first loser retreats through the hex of the second, which fails to hold and retreats; then, as a
        // loser of its own, the second finds no way out and is eliminated.
        val events =
            listOf(
                CombatEvent.CounterRetreated(first, HexCoord(0, 0), HexCoord(2, 0)),
                CombatEvent.StandCheck(second, face = 6, held = false),
                CombatEvent.CounterRetreated(second, HexCoord(1, 0), HexCoord(2, -1)),
                CombatEvent.CounterEliminated(second, HexCoord(2, -1)),
            )

        val outcome = CombatPanelModel.Outcome.of(CombatResult(battle, events))

        assertEquals(listOf(first), outcome.attackersRetreated)
        assertEquals(listOf(second), outcome.attackersEliminated)
        assertEquals(emptyList(), outcome.standChecks)
    }

    private fun outcome(vararg events: CombatEvent) = CombatPanelModel.Outcome.of(CombatResult(battle, events.toList()))

    @Test
    fun theLossesOfEachSideAreToldApart() {
        val outcome =
            outcome(
                CombatEvent.CounterEliminated(first, HexCoord(0, 0)),
                CombatEvent.CounterRetreated(second, HexCoord(1, 0), HexCoord(2, 0)),
                CombatEvent.CounterEliminated(defender, HexCoord(1, 1)),
            )

        assertEquals(
            listOf(
                Res.string.combat_eliminated_enemy to listOf(defender),
                Res.string.combat_eliminated_own to listOf(first),
                Res.string.combat_retreated_own to listOf(second),
            ),
            casualties(outcome),
        )
        assertEquals(
            listOf(Res.string.combat_retreated_enemy to listOf(defender)),
            casualties(outcome(CombatEvent.CounterRetreated(defender, HexCoord(1, 1), HexCoord(2, 1)))),
        )
    }

    @Test
    fun withoutLossesThereAreNoLines() {
        assertEquals(emptyList(), casualties(outcome()))
    }

    @Test
    fun aStandCheckReadsAsASentence() {
        val context = RealGames.context(RealGames.ADVANCED)
        val counter = context.catalog.counters.first { it.type == CounterType.AIR }
        val nation = context.catalog.nation(counter.nation)!!.name

        fun told(
            text: StringResource,
            language: AppLanguage = AppLanguage.SPANISH,
        ): String {
            val check = CombatPanelModel.StandCheck(counter.id, face = 7, held = false, fate = null)
            return composed(language, content = { Text(standText(context, text, check)) }) { it.labels().single() }
        }
        assertEquals(
            "La retirada arrastra a una ficha aérea de $nation (dado 7), que se repliega.",
            told(Res.string.combat_stand_retreated),
        )
        assertEquals(
            "The retreat sweeps along one air counter of $nation (die 7), which is eliminated.",
            told(Res.string.combat_stand_eliminated, AppLanguage.ENGLISH),
        )
        applyAppLocale("es")
    }
}

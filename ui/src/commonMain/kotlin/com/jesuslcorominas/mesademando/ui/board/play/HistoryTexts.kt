package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.runtime.Composable
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.ui.components.joinedList
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.game.hud.LogEntry
import com.jesuslcorominas.mesademando.ui.game.hud.counterTypeName
import com.jesuslcorominas.mesademando.ui.game.hud.entryText
import com.jesuslcorominas.mesademando.ui.game.hud.nationName
import com.jesuslcorominas.mesademando.ui.game.hud.phaseName
import com.jesuslcorominas.mesademando.ui.game.hud.placeName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.history_advanced
import com.jesuslcorominas.mesademando.ui.resources.history_advanced_within
import com.jesuslcorominas.mesademando.ui.resources.history_block
import com.jesuslcorominas.mesademando.ui.resources.history_by_air
import com.jesuslcorominas.mesademando.ui.resources.history_by_land
import com.jesuslcorominas.mesademando.ui.resources.history_by_sea
import com.jesuslcorominas.mesademando.ui.resources.history_carrier_air
import com.jesuslcorominas.mesademando.ui.resources.history_carrier_naval
import com.jesuslcorominas.mesademando.ui.resources.history_dice
import com.jesuslcorominas.mesademando.ui.resources.history_disembarked
import com.jesuslcorominas.mesademando.ui.resources.history_embarked
import com.jesuslcorominas.mesademando.ui.resources.history_losses
import com.jesuslcorominas.mesademando.ui.resources.history_moved
import com.jesuslcorominas.mesademando.ui.resources.history_moved_within
import com.jesuslcorominas.mesademando.ui.resources.history_placed
import com.jesuslcorominas.mesademando.ui.resources.history_reinforcements_lost
import com.jesuslcorominas.mesademando.ui.resources.history_retreats
import com.jesuslcorominas.mesademando.ui.resources.history_round
import com.jesuslcorominas.mesademando.ui.resources.history_rounds
import com.jesuslcorominas.mesademando.ui.resources.history_strait
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The text of a line of the history: whole sentences that say everything the line holds, so it reads the same
 * on screen and to a screen reader, and the map is never the only way to know what happened.
 */
@Composable
internal fun historyLineText(
    context: GameContext,
    line: HistoryLine,
): String =
    when (line) {
        is HistoryLine.Moved -> {
            val from = placeName(context, line.from)
            val to = placeName(context, line.to)
            val medium = stringResource(medium(line.type))
            // Two hexes of the same place have the same name: «from X to X» would say nothing.
            val moved =
                if (from == to) {
                    counterSentence(context, Res.string.history_moved_within, line.counter, medium, from)
                } else {
                    counterSentence(context, Res.string.history_moved, line.counter, medium, from, to)
                }
            val straits = line.straits.map { stringResource(Res.string.history_strait, placeName(context, it)) }
            (listOf(moved) + straits).joinToString(" ")
        }
        is HistoryLine.Embarked ->
            counterSentence(
                context,
                Res.string.history_embarked,
                line.counter,
                stringResource(carrier(line.carrierType)),
                placeName(context, line.path.lastOrNull() ?: line.from),
            )
        is HistoryLine.Disembarked ->
            counterSentence(
                context,
                Res.string.history_disembarked,
                line.counter,
                stringResource(carrier(line.carrierType)),
                placeName(context, line.hex),
            )
        is HistoryLine.Advanced -> {
            val from = placeName(context, line.from)
            val to = placeName(context, line.to)
            if (from == to) {
                counterSentence(context, Res.string.history_advanced_within, line.counter, from)
            } else {
                counterSentence(context, Res.string.history_advanced, line.counter, from, to)
            }
        }
        is HistoryLine.Placed ->
            counterSentence(context, Res.string.history_placed, line.counter, placeName(context, line.hex))
        is HistoryLine.ReinforcementsLost ->
            pluralStringResource(Res.plurals.history_reinforcements_lost, line.counters.size, line.counters.size)
        is HistoryLine.Combat -> combatText(context, line)
        is HistoryLine.Told -> entryText(context, line.entry)
    }

/** The heading of a block of the history: the side that played it and the phase. */
@Composable
internal fun historyBlockText(block: HistoryBlock): String =
    stringResource(Res.string.history_block, sideName(block.side), phaseName(block.phase))

@Composable
private fun combatText(
    context: GameContext,
    line: HistoryLine.Combat,
): String {
    // Who beat whom where, as the game log tells it.
    val result =
        entryText(
            context,
            LogEntry.Combat(line.attackerNations, line.defenderNations, line.targets, line.winner),
        )
    val rounds = line.rounds.map { roundText(it) }
    val dice =
        when (rounds.size) {
            0 -> null
            1 ->
                stringResource(
                    Res.string.history_dice,
                    faces(line.rounds[0].attackerFaces),
                    faces(line.rounds[0].defenderFaces),
                )
            else -> stringResource(Res.string.history_rounds, joinedList(rounds))
        }
    val lost =
        line.lost.size
            .takeIf { it > 0 }
            ?.let { pluralStringResource(Res.plurals.history_losses, it, it) }
    val retreated =
        line.retreated.size
            .takeIf { it > 0 }
            ?.let { pluralStringResource(Res.plurals.history_retreats, it, it) }
    return listOfNotNull(result, dice, lost, retreated).joinToString(" ")
}

@Composable
private fun roundText(round: CombatRound): String =
    stringResource(Res.string.history_round, faces(round.attackerFaces), faces(round.defenderFaces))

/** The faces of one roller, added up when it threw more than one die. */
private fun faces(of: List<Int>): String = of.joinToString("+")

private fun medium(type: CounterType): StringResource =
    when (type) {
        CounterType.LAND -> Res.string.history_by_land
        CounterType.NAVAL -> Res.string.history_by_sea
        CounterType.AIR -> Res.string.history_by_air
    }

private fun carrier(type: CounterType): StringResource =
    if (type == CounterType.AIR) Res.string.history_carrier_air else Res.string.history_carrier_naval

/** [text] with the nation of [counter] first, its type second and then [rest], as the lines of the game log say it. */
@Composable
private fun counterSentence(
    context: GameContext,
    text: StringResource,
    counter: CounterId,
    vararg rest: String,
): String {
    val data = context.counter(counter)
    val nation = data?.let { nationName(context, it.nation) } ?: counter.value
    val type = data?.let { counterTypeName(it.type).lowercase() }.orEmpty()
    return stringResource(text, nation, type, *rest)
}

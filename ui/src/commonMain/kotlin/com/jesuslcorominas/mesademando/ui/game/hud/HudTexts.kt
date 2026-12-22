package com.jesuslcorominas.mesademando.ui.game.hud

import androidx.compose.runtime.Composable
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.PhaseId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.setup.TurnPeriod
import com.jesuslcorominas.mesademando.ui.components.joinedList
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.components.sideNames
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.hud_hex
import com.jesuslcorominas.mesademando.ui.resources.hud_period_one_year
import com.jesuslcorominas.mesademando.ui.resources.hud_period_two_years
import com.jesuslcorominas.mesademando.ui.resources.log_city
import com.jesuslcorominas.mesademando.ui.resources.log_combat_attacker
import com.jesuslcorominas.mesademando.ui.resources.log_combat_defender
import com.jesuslcorominas.mesademando.ui.resources.log_combat_none
import com.jesuslcorominas.mesademando.ui.resources.log_game_drawn
import com.jesuslcorominas.mesademando.ui.resources.log_game_won
import com.jesuslcorominas.mesademando.ui.resources.log_lost
import com.jesuslcorominas.mesademando.ui.resources.log_nation_conquered
import com.jesuslcorominas.mesademando.ui.resources.log_nation_liberated
import com.jesuslcorominas.mesademando.ui.resources.log_retreat
import com.jesuslcorominas.mesademando.ui.resources.log_roll
import com.jesuslcorominas.mesademando.ui.resources.log_surrendered
import com.jesuslcorominas.mesademando.ui.resources.log_territory_conquered
import com.jesuslcorominas.mesademando.ui.resources.log_territory_liberated
import com.jesuslcorominas.mesademando.ui.resources.log_turn_initiative
import com.jesuslcorominas.mesademando.ui.resources.log_turn_order
import com.jesuslcorominas.mesademando.ui.resources.log_war_attacked
import com.jesuslcorominas.mesademando.ui.resources.log_war_scheduled
import com.jesuslcorominas.mesademando.ui.resources.month_1
import com.jesuslcorominas.mesademando.ui.resources.month_10
import com.jesuslcorominas.mesademando.ui.resources.month_11
import com.jesuslcorominas.mesademando.ui.resources.month_12
import com.jesuslcorominas.mesademando.ui.resources.month_2
import com.jesuslcorominas.mesademando.ui.resources.month_3
import com.jesuslcorominas.mesademando.ui.resources.month_4
import com.jesuslcorominas.mesademando.ui.resources.month_5
import com.jesuslcorominas.mesademando.ui.resources.month_6
import com.jesuslcorominas.mesademando.ui.resources.month_7
import com.jesuslcorominas.mesademando.ui.resources.month_8
import com.jesuslcorominas.mesademando.ui.resources.month_9
import com.jesuslcorominas.mesademando.ui.resources.move_type_air
import com.jesuslcorominas.mesademando.ui.resources.move_type_land
import com.jesuslcorominas.mesademando.ui.resources.move_type_naval
import com.jesuslcorominas.mesademando.ui.resources.phase_combat
import com.jesuslcorominas.mesademando.ui.resources.phase_deployment
import com.jesuslcorominas.mesademando.ui.resources.phase_end
import com.jesuslcorominas.mesademando.ui.resources.phase_movement
import com.jesuslcorominas.mesademando.ui.resources.phase_reinforcements
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Names of the phases, by the id the ruleset gives them. A table of translations, not of rules: which
 * phases a turn has and in what order comes from the ruleset ([com.jesuslcorominas.mesademando.core.game.TurnSequence.phasesOf]).
 * A phase without a name here shows its id.
 */
internal object PhasePresentation {
    private val names: Map<String, StringResource> =
        mapOf(
            "deployment" to Res.string.phase_deployment,
            "reinforcements" to Res.string.phase_reinforcements,
            "movement" to Res.string.phase_movement,
            "combat" to Res.string.phase_combat,
            "end" to Res.string.phase_end,
        )

    fun nameOf(phase: PhaseId): StringResource? = names[phase.value]
}

@Composable
internal fun phaseName(phase: PhaseId): String =
    PhasePresentation.nameOf(phase)?.let { stringResource(it) } ?: phase.value

private val MONTHS =
    listOf(
        Res.string.month_1,
        Res.string.month_2,
        Res.string.month_3,
        Res.string.month_4,
        Res.string.month_5,
        Res.string.month_6,
        Res.string.month_7,
        Res.string.month_8,
        Res.string.month_9,
        Res.string.month_10,
        Res.string.month_11,
        Res.string.month_12,
    )

/**
 * «Sep–dic 1939», or «Nov 1939 – feb 1940» when the period spans two years. With [capitalized] false the first
 * letter is left as the month names have it, for a period that does not start the text.
 */
@Composable
internal fun periodText(
    period: TurnPeriod,
    capitalized: Boolean = true,
): String {
    val first = stringResource(MONTHS[period.first.month - 1])
    val last = stringResource(MONTHS[period.last.month - 1])
    val text =
        if (period.first.year == period.last.year) {
            if (period.first.month == period.last.month) {
                "$first ${period.first.year}"
            } else {
                stringResource(Res.string.hud_period_one_year, first, last, period.first.year)
            }
        } else {
            stringResource(Res.string.hud_period_two_years, first, period.first.year, last, period.last.year)
        }
    return if (capitalized) text.replaceFirstChar { it.uppercaseChar() } else text
}

@Composable
internal fun counterTypeName(type: CounterType): String =
    stringResource(
        when (type) {
            CounterType.LAND -> Res.string.move_type_land
            CounterType.NAVAL -> Res.string.move_type_naval
            CounterType.AIR -> Res.string.move_type_air
        },
    )

/** Name of [nation] as the catalog names it. */
internal fun nationName(
    context: GameContext,
    nation: NationId,
): String = context.catalog.nation(nation)?.name ?: nation.value

internal fun territoryName(
    context: GameContext,
    territory: TerritoryId,
): String = context.map.territory(territory)?.name ?: territory.value

/** Where [hex] is, for a sentence: its city, else its territory, else its coordinates. */
@Composable
internal fun placeName(
    context: GameContext,
    hex: HexCoord,
): String =
    context.map
        .hex(hex)
        ?.city
        ?.name
        ?: context.map.territoryAt(hex)?.name
        ?: stringResource(Res.string.hud_hex, hex.q, hex.r)

/** The text of a line of the game log. */
@Composable
internal fun entryText(
    context: GameContext,
    entry: LogEntry,
): String {
    fun nation(id: NationId) = nationName(context, id)
    return when (entry) {
        is LogEntry.TurnBegan -> {
            val order = sideNames(entry.order)
            if (entry.initiative.isEmpty()) {
                stringResource(Res.string.log_turn_order, entry.turn, order)
            } else {
                val rolls = entry.initiative.map { stringResource(Res.string.log_roll, sideName(it.side), it.value) }
                stringResource(Res.string.log_turn_initiative, entry.turn, joinedList(rolls), order)
            }
        }
        is LogEntry.EnteredWar ->
            if (entry.attackedBy == null) {
                stringResource(Res.string.log_war_scheduled, nation(entry.nation), sideName(entry.side))
            } else {
                stringResource(
                    Res.string.log_war_attacked,
                    nation(entry.nation),
                    sideName(entry.side),
                    nation(entry.attackedBy),
                )
            }
        is LogEntry.Combat -> {
            val text =
                when (entry.winner) {
                    CombatWinner.ATTACKER -> Res.string.log_combat_attacker
                    CombatWinner.DEFENDER -> Res.string.log_combat_defender
                    null -> Res.string.log_combat_none
                }
            val places = joinedList(entry.targets.map { placeName(context, it) })
            stringResource(
                text,
                joinedList(entry.attackers.map(::nation)),
                joinedList(entry.defenders.map(::nation)),
                places,
            )
        }
        is LogEntry.CounterLost -> counterSentence(context, Res.string.log_lost, entry.counter, entry.hex)
        is LogEntry.CounterRetreated -> counterSentence(context, Res.string.log_retreat, entry.counter, entry.to)
        is LogEntry.CityTaken -> {
            val city =
                context.map.cityHex(entry.city)?.let {
                    context.map
                        .hex(it)
                        ?.city
                        ?.name
                } ?: entry.city.value
            stringResource(Res.string.log_city, nation(entry.to), city, nation(entry.from))
        }
        is LogEntry.TerritoryConquered ->
            stringResource(Res.string.log_territory_conquered, territoryName(context, entry.territory))
        is LogEntry.TerritoryLiberated ->
            stringResource(Res.string.log_territory_liberated, territoryName(context, entry.territory))
        is LogEntry.Surrendered ->
            pluralStringResource(
                Res.plurals.log_surrendered,
                entry.counters,
                entry.counters,
                territoryName(context, entry.territory),
            )
        is LogEntry.NationConquered -> stringResource(Res.string.log_nation_conquered, nation(entry.nation))
        is LogEntry.NationLiberated -> stringResource(Res.string.log_nation_liberated, nation(entry.nation))
        is LogEntry.GameOver ->
            when (val result = entry.result) {
                is GameResult.Won -> stringResource(Res.string.log_game_won, sideNames(result.sides))
                is GameResult.Drawn -> stringResource(Res.string.log_game_drawn)
            }
    }
}

@Composable
private fun counterSentence(
    context: GameContext,
    text: StringResource,
    counter: CounterId,
    hex: HexCoord,
): String {
    val data = context.counter(counter)
    val nation = data?.let { nationName(context, it.nation) } ?: counter.value
    val type = data?.let { counterTypeName(it.type).lowercase() }.orEmpty()
    return stringResource(text, nation, type, placeName(context, hex))
}

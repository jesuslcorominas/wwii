package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.conquest.ConquestEvent
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent

/** A one-line summary of a played game, for the test log. */
fun Europe1939AiWorld.Played.summary(): String {
    val byType = actions.groupingBy { it::class.simpleName.orEmpty() }.eachCount().toSortedMap()
    val combats = events.filterIsInstance<CombatEvent.CombatResolved>().size
    val captures = events.filterIsInstance<ConquestEvent.CityCaptured>().size
    val entries = events.filterIsInstance<DiplomacyEvent.NationEnteredWar>().map { "${it.nation.value}:${it.cause}" }
    val sorted = turnNanos.sorted()
    return "result=${end.result} actions=$byType combats=$combats captures=$captures entries=$entries " +
        "turnMs median=${sorted[sorted.size / 2] / 1_000_000} max=${sorted.last() / 1_000_000}"
}

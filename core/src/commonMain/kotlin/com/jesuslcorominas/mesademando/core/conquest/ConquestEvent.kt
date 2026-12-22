package com.jesuslcorominas.mesademando.core.conquest

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId

/** Where a territory stands, derived from who controls its cities (see [Conquest.statusOf]). */
enum class TerritoryStatus {
    /** Every city is held by its nation, by its side or by an allied side. */
    FREE,

    /** Some of its cities, not all, are held by an enemy side. */
    INVADED,

    /** It has cities and none is held by its nation, its side or an allied side. */
    CONQUERED,
}

/** Events of the conquest rules, emitted when a side closes its turn. */
sealed interface ConquestEvent : GameEvent {
    /** [city] went from [from] to [to]: taken by an enemy, or given back to its own nation. */
    data class CityCaptured(
        val city: CityId,
        val from: NationId,
        val to: NationId,
    ) : ConquestEvent

    /** [territory], of [nation], has just been conquered. */
    data class TerritoryConquered(
        val territory: TerritoryId,
        val nation: NationId,
    ) : ConquestEvent

    /** The land [counters] of the nation of [territory] that stood in it surrendered: they are eliminated. */
    data class CountersSurrendered(
        val territory: TerritoryId,
        val counters: List<CounterId>,
    ) : ConquestEvent

    /** [territory], of [nation], was conquered and has got back at least one of its cities. */
    data class TerritoryLiberated(
        val territory: TerritoryId,
        val nation: NationId,
    ) : ConquestEvent

    /** Every territory of [nation] is conquered: it gets no reinforcements until one is liberated. */
    data class NationConquered(
        val nation: NationId,
    ) : ConquestEvent

    /** [nation] was conquered and has got back one of its territories. */
    data class NationLiberated(
        val nation: NationId,
    ) : ConquestEvent
}

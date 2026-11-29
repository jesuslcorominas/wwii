package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.catalog.NationCatalog
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.HexMap
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.setup.GameSetup
import com.jesuslcorominas.wwii.core.setup.SpecialId

/** A reference of a rules config that the map, catalog or setup it is played with does not have. */
sealed class RulesContextIssue {
    abstract val message: String

    override fun toString(): String = message

    /** War entry names a nation the catalog does not have. */
    data class UnknownNation(
        val nation: NationId,
    ) : RulesContextIssue() {
        override val message get() = "War entry references unknown nation $nation"
    }

    /** A city victory condition names a city the map does not have. */
    data class UnknownCity(
        val city: CityId,
    ) : RulesContextIssue() {
        override val message get() = "City victory references unknown city $city"
    }

    /** A turn order segment starts after the last turn of the campaign, so it never applies. */
    data class TurnOrderSegmentAfterLastTurn(
        val fromTurn: Int,
        val lastTurn: Int,
    ) : RulesContextIssue() {
        override val message get() = "Turn order segment from turn $fromTurn starts after the last turn ($lastTurn)"
    }

    /** A side with nations in the catalog does not play in a turn order segment: it would never take its turn. */
    data class SideMissingFromTurnOrder(
        val side: Side,
        val fromTurn: Int,
    ) : RulesContextIssue() {
        override val message get() = "Side $side has nations but does not play in the turn order from turn $fromTurn"
    }

    /** A turn order segment names a side without nations in the catalog. */
    data class SideWithoutNations(
        val side: Side,
        val fromTurn: Int,
    ) : RulesContextIssue() {
        override val message get() = "Turn order from turn $fromTurn names side $side, which has no nations"
    }

    /** The special selection names a special the setup does not have. */
    data class UnknownSpecial(
        val special: SpecialId,
    ) : RulesContextIssue() {
        override val message get() = "Special selection references unknown special $special"
    }
}

/**
 * Checks that a rules config fits the data it is played with: every nation of the war entry is in the
 * catalog, every city of the city victory is on the map, every special the selection names is in the
 * setup, and the turn order makes every side with nations play and starts its segments within the
 * campaign. The config is valid on its own; this is the cross check a game runs before using them
 * together.
 */
object RulesContextValidator {
    fun validate(
        config: RulesConfig,
        catalog: NationCatalog,
        map: HexMap,
        setup: GameSetup,
    ): List<RulesContextIssue> {
        val nations =
            config.warEntry.delayed
                .map { it.nation }
                .filter { catalog.nation(it) == null }
                .map(RulesContextIssue::UnknownNation)
        val cities =
            config.cityVictory.conditions
                .flatMap { it.cities }
                .distinct()
                .filter { map.cityHex(it) == null }
                .map(RulesContextIssue::UnknownCity)
        val specials =
            (config.specials as? SpecialSelection.Only)
                ?.ids
                .orEmpty()
                .sortedBy { it.value }
                .filter { setup.special(it) == null }
                .map(RulesContextIssue::UnknownSpecial)
        return nations + cities + specials + turnOrder(config.turnOrder, catalog, setup.turns)
    }

    private fun turnOrder(
        order: TurnOrder,
        catalog: NationCatalog,
        lastTurn: Int,
    ): List<RulesContextIssue> {
        val playing =
            catalog.nations
                .map { it.initialSide }
                .filter { it != Side.NEUTRAL }
                .toSet()
        return order.segments.flatMap { segment ->
            val sides = segment.rule.sides
            val late =
                if (segment.fromTurn > lastTurn) {
                    listOf(RulesContextIssue.TurnOrderSegmentAfterLastTurn(segment.fromTurn, lastTurn))
                } else {
                    emptyList()
                }
            val missing =
                Side.entries
                    .filter { it in playing && it !in sides }
                    .map { RulesContextIssue.SideMissingFromTurnOrder(it, segment.fromTurn) }
            val empty =
                sides
                    .filter { it !in playing }
                    .map { RulesContextIssue.SideWithoutNations(it, segment.fromTurn) }
            late + missing + empty
        }
    }
}

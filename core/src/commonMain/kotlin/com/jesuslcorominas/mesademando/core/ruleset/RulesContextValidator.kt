package com.jesuslcorominas.mesademando.core.ruleset

import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.NationRole
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.SpecialId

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

    /** A delayed entry comes after the last turn of the campaign: the nation would never enter. */
    data class EntryAfterLastTurn(
        val nation: NationId,
        val earliestTurn: Int,
        val lastTurn: Int,
    ) : RulesContextIssue() {
        override val message get() = "War entry of $nation in turn $earliestTurn comes after the last turn $lastTurn"
    }

    /** A neutral has a delayed entry: neutrals enter the war only when attacked. */
    data class DelayedNeutral(
        val nation: NationId,
    ) : RulesContextIssue() {
        override val message get() = "Neutral nation $nation cannot have a delayed war entry"
    }

    /** A late entry nation of the catalog has no delayed entry: it would never enter the war. */
    data class LateEntryWithoutTurn(
        val nation: NationId,
    ) : RulesContextIssue() {
        override val message get() = "Late entry nation $nation has no war entry turn"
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

    /**
     * A nation that starts out of the war deploys in [territory], which is not its own: out of the war it could
     * neither move nor place reinforcements there.
     */
    data class OutOfWarDeploysAbroad(
        val nation: NationId,
        val territory: TerritoryId,
    ) : RulesContextIssue() {
        override val message get() =
            "Nation $nation starts out of the war but deploys in $territory, which is not its own"
    }

    /**
     * A nation with no territory in the playable area gets a reinforcement in [turn], when it may still be out of
     * the war: out of the war it only places at home, so it would lose that reinforcement.
     */
    data class OutOfWarReinforcementWithoutTerritory(
        val nation: NationId,
        val turn: Int,
    ) : RulesContextIssue() {
        override val message get() =
            "Nation $nation has no territory to place its reinforcement of turn $turn while out of the war"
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
 * catalog, is not neutral and enters within the campaign, every late entry nation has an entry turn,
 * every city of the city victory is on the map, every special the selection names is in the setup, every
 * nation that starts out of the war deploys only in its own territories, and the turn order makes every side
 * with nations play and starts its segments within the campaign. The
 * config is valid on its own; this is the cross check a game runs before using them together.
 *
 * Rules are written for the whole campaign. Whether an entry or a turn order segment comes after the last turn
 * ([RulesContextIssue.EntryAfterLastTurn], [RulesContextIssue.TurnOrderSegmentAfterLastTurn]) is only checked
 * against a setup shaped as a campaign: one that starts in turn 1 with the whole map and every nation. A
 * scenario covers only part of the campaign, and what the rules schedule after its last turn simply never
 * comes. The campaign of the same data is still checked, since it is validated with every ruleset it is
 * offered with. Entries of nations the setup leaves out are never checked against its turns: they do not play.
 */
object RulesContextValidator {
    fun validate(
        config: RulesConfig,
        catalog: NationCatalog,
        map: HexMap,
        setup: GameSetup,
    ): List<RulesContextIssue> {
        val delayed = config.warEntry.delayed
        val campaign = setup.firstTurn == 1 && setup.region == null && setup.activeNations == null
        val nations =
            delayed.flatMap { entry ->
                val nation = catalog.nation(entry.nation)
                when {
                    nation == null -> listOf(RulesContextIssue.UnknownNation(entry.nation))
                    nation.role == NationRole.NEUTRAL -> listOf(RulesContextIssue.DelayedNeutral(entry.nation))
                    else -> emptyList()
                } +
                    if (campaign && setup.isActive(entry.nation) && entry.earliestTurn > setup.lastTurn) {
                        listOf(RulesContextIssue.EntryAfterLastTurn(entry.nation, entry.earliestTurn, setup.lastTurn))
                    } else {
                        emptyList()
                    }
            }
        val withoutTurn =
            catalog.nations
                .filter { it.lateEntry && config.warEntry.entryOf(it.id) == null }
                .map { RulesContextIssue.LateEntryWithoutTurn(it.id) }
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
        return nations + withoutTurn + cities + specials + deploymentsAbroad(config, catalog, map, setup) +
            reinforcementsWithoutTerritory(config, catalog, map, setup) +
            turnOrder(config.turnOrder, catalog, setup.lastTurn, campaign)
    }

    /**
     * Deployments of nations that start out of the war in a territory that is not theirs. A nation starts out of
     * the war as the engine decides it: the starting status of the setup, or else a delayed entry that has not
     * come before the first turn. Neutrals are left to the setup checks, which keep them in their own territory.
     */
    private fun deploymentsAbroad(
        config: RulesConfig,
        catalog: NationCatalog,
        map: HexMap,
        setup: GameSetup,
    ): List<RulesContextIssue> {
        fun startsOutOfTheWar(nation: NationId): Boolean {
            setup.initialStatus[nation]?.let { return !it.atWar && it.side != Side.NEUTRAL }
            if (catalog.nation(nation)?.role == NationRole.NEUTRAL) return false
            val entry = config.warEntry.entryOf(nation) ?: return false
            return entry.earliestTurn >= setup.firstTurn
        }
        return setup.deployment
            .filter { deployment ->
                val owner = map.territory(deployment.territory)?.nation ?: return@filter false
                owner != deployment.nation && startsOutOfTheWar(deployment.nation)
            }.map { RulesContextIssue.OutOfWarDeploysAbroad(it.nation, it.territory) }
    }

    /**
     * Base reinforcements of nations with no territory in the playable area in a turn they may still be out of the
     * war: they would find nowhere to place them. Whether a nation is out of the war in a turn follows the engine:
     * the starting status of the setup, or else the status of the ruleset, and then only the delayed entries due
     * within the setup are made. Neutrals are left to the setup checks, and late entry nations without an entry to
     * [RulesContextIssue.LateEntryWithoutTurn]. Key city bonuses arrive on a condition, not in a turn, and are not
     * checked.
     */
    private fun reinforcementsWithoutTerritory(
        config: RulesConfig,
        catalog: NationCatalog,
        map: HexMap,
        setup: GameSetup,
    ): List<RulesContextIssue> {
        fun mayBeOutOfTheWarIn(
            nation: NationId,
            turn: Int,
        ): Boolean {
            val found = catalog.nation(nation) ?: return false
            val entry = config.warEntry.entryOf(nation)
            val initial = setup.initialStatus[nation]
            val atWarAtStart =
                when {
                    initial != null -> initial.side == Side.NEUTRAL || initial.atWar
                    found.role == NationRole.NEUTRAL -> true
                    entry == null -> true
                    else -> entry.earliestTurn < setup.firstTurn
                }
            if (atWarAtStart) return false
            val scheduled = entry != null && entry.earliestTurn >= setup.firstTurn
            return !scheduled || turn < entry.earliestTurn
        }
        val withTerritory =
            map.territories
                .filter { setup.inRegion(it.id) }
                .map { it.nation }
                .toSet()
        return setup.reinforcements
            .filter { setup.isActive(it.nation) && it.nation !in withTerritory }
            .filter { mayBeOutOfTheWarIn(it.nation, it.turn) }
            .map { RulesContextIssue.OutOfWarReinforcementWithoutTerritory(it.nation, it.turn) }
            .distinct()
    }

    private fun turnOrder(
        order: TurnOrder,
        catalog: NationCatalog,
        lastTurn: Int,
        campaign: Boolean,
    ): List<RulesContextIssue> {
        val playing =
            catalog.nations
                .map { it.initialSide }
                .filter { it != Side.NEUTRAL }
                .toSet()
        return order.segments.flatMap { segment ->
            val sides = segment.rule.sides
            val late =
                if (campaign && segment.fromTurn > lastTurn) {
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

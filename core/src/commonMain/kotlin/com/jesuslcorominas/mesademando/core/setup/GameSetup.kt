package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.nation.BELLIGERENT_SIDES
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig

/** [counts] of [nation] placed in [territory] when the game starts. */
data class Deployment(
    val nation: NationId,
    val territory: TerritoryId,
    val counts: CounterCounts,
)

/** [counts] that [nation] receives at the start of [turn], a turn of the setup ([GameSetup.firstTurn] on). */
data class Reinforcement(
    val turn: Int,
    val nation: NationId,
    val counts: CounterCounts,
)

/**
 * How a game starts and grows: the initial deployment, the base reinforcement table and the optional
 * special reinforcements, for the nations of one catalog.
 *
 * A setup is a scenario: it can cover only some turns ([firstTurn] to [lastTurn]), a part of the map
 * ([region]) and some of the nations ([activeNations]), start with cities and nations as they are at that
 * point of the war ([initialCityOwners], [initialStatus]) and bring its own city conditions ([victory]).
 * Without those fields it is the whole campaign: every turn from 1, the whole map, every nation of the
 * catalog as the catalog and the map say, and the city conditions of the rules.
 *
 * Every counter of the catalog enters at most once: deployment plus reinforcements plus every bonus
 * of every special never exceed the catalog. A [GameSetup] only exists validated against its catalog:
 * build it with [GameSetup.build] or load it with `SetupJson.decode`.
 */
class GameSetup private constructor(
    val id: String,
    val name: String,
    /** Id of the [NationCatalog] these data are written for. */
    val catalogId: String,
    /**
     * Last turn of the game. Turns keep the numbering of the campaign: a scenario that covers part of it
     * starts in [firstTurn] and ends here. Reinforcement turns go from [firstTurn] to [lastTurn].
     */
    val lastTurn: Int,
    val deployment: List<Deployment>,
    val reinforcements: List<Reinforcement>,
    val specials: List<SpecialReinforcement>,
    /** Dates of the campaign turns, or null when the setup gives none. */
    val calendar: CampaignCalendar?,
    /** First turn played after the initial deployment (turn 0). The whole campaign starts in turn 1. */
    val firstTurn: Int,
    /**
     * Territories that make up the playable area, or null for the whole map. The area is the land of these
     * territories plus the sea and lake hexes next to it.
     */
    val region: List<TerritoryId>?,
    /** Nations that take part, or null for every nation of the catalog. */
    val activeNations: List<NationId>?,
    /** Owner of each city whose owner is not the nation of its territory when the game starts. */
    val initialCityOwners: Map<CityId, NationId>,
    /** Side and war status of each nation that does not start as its catalog says. */
    val initialStatus: Map<NationId, StartingStatus>,
    /** City conditions of the scenario, which replace those of the rules; null to keep those of the rules. */
    val victory: List<CityVictoryCondition>?,
    /** Short text that puts the setup in context for the players, or null; never blank. */
    val description: String?,
) {
    /** How many turns are played, from [firstTurn] to [lastTurn]. */
    val turnCount: Int get() = lastTurn - firstTurn + 1

    fun deploymentOf(nation: NationId): List<Deployment> = deployment.filter { it.nation == nation }

    fun reinforcementsAt(turn: Int): List<Reinforcement> = reinforcements.filter { it.turn == turn }

    fun reinforcementsOf(nation: NationId): List<Reinforcement> = reinforcements.filter { it.nation == nation }

    /** Counters [nation] deploys at the start (without specials). */
    fun deployedCountOf(nation: NationId): CounterCounts = CounterCounts.sum(deploymentOf(nation).map { it.counts })

    /** Counters [nation] receives over the whole campaign in the base table (without specials). */
    fun reinforcementCountOf(nation: NationId): CounterCounts =
        CounterCounts.sum(reinforcementsOf(nation).map { it.counts })

    /** Deployment plus base reinforcements of [nation]. */
    fun baseTotalOf(nation: NationId): CounterCounts = deployedCountOf(nation) + reinforcementCountOf(nation)

    fun special(id: SpecialId): SpecialReinforcement? = specials.firstOrNull { it.id == id }

    /** Whether [nation] takes part: it is one of [activeNations], or there is no such list. */
    fun isActive(nation: NationId): Boolean = activeNations?.contains(nation) ?: true

    /** Whether [territory] is part of the playable area: it is in [region], or there is no region. */
    fun inRegion(territory: TerritoryId): Boolean = region?.contains(territory) ?: true

    /** Side [nation] starts on: the one of [initialStatus] or, if it has none, its initial side in [catalog]. */
    fun startingSideOf(
        nation: NationId,
        catalog: NationCatalog,
    ): Side? = initialStatus[nation]?.side ?: catalog.nation(nation)?.initialSide

    /**
     * Sides that take turns: those of the [activeNations] on their starting side ([startingSideOf]), without
     * neutrals; null when there is no such list and every side of the rules plays.
     */
    fun playingSides(catalog: NationCatalog): Set<Side>? =
        activeNations
            ?.mapNotNull { startingSideOf(it, catalog) }
            ?.filter { it != Side.NEUTRAL }
            ?.toSet()

    /** Sides that take part, in side order: [playingSides], or every belligerent side when it is null. */
    fun sidesOfTheGame(catalog: NationCatalog): List<Side> =
        playingSides(catalog).let { sides -> BELLIGERENT_SIDES.filter { sides == null || it in sides } }

    /** City conditions of a game with [rules]: those of this setup, which replace those of the rules, or those. */
    fun cityVictoryWith(rules: RulesConfig): List<CityVictoryCondition> = victory ?: rules.cityVictory.conditions

    override fun equals(other: Any?): Boolean =
        other is GameSetup &&
            id == other.id &&
            name == other.name &&
            catalogId == other.catalogId &&
            firstTurn == other.firstTurn &&
            lastTurn == other.lastTurn &&
            deployment == other.deployment &&
            reinforcements == other.reinforcements &&
            specials == other.specials &&
            calendar == other.calendar &&
            region == other.region &&
            activeNations == other.activeNations &&
            initialCityOwners == other.initialCityOwners &&
            initialStatus == other.initialStatus &&
            victory == other.victory &&
            description == other.description

    override fun hashCode(): Int =
        listOf(
            id,
            name,
            catalogId,
            firstTurn,
            lastTurn,
            deployment,
            reinforcements,
            specials,
            calendar,
            region,
            activeNations,
            initialCityOwners,
            initialStatus,
            victory,
            description,
        ).hashCode()

    override fun toString(): String =
        "GameSetup($id, turns $firstTurn..$lastTurn, ${deployment.size} deployments, " +
            "${reinforcements.size} reinforcements, ${specials.size} specials)"

    companion object {
        /**
         * Validates against [catalog] and builds a setup. Throws [InvalidSetupException] listing every problem.
         * The scenario fields default to the whole campaign. Throws [IllegalArgumentException] if [description] is
         * blank.
         */
        fun build(
            id: String,
            name: String,
            catalogId: String,
            lastTurn: Int,
            deployment: List<Deployment>,
            reinforcements: List<Reinforcement>,
            specials: List<SpecialReinforcement>,
            catalog: NationCatalog,
            calendar: CampaignCalendar? = null,
            firstTurn: Int = 1,
            region: List<TerritoryId>? = null,
            activeNations: List<NationId>? = null,
            initialCityOwners: Map<CityId, NationId> = emptyMap(),
            initialStatus: Map<NationId, StartingStatus> = emptyMap(),
            victory: List<CityVictoryCondition>? = null,
            description: String? = null,
        ): GameSetup {
            require(description == null || description.isNotBlank()) { "description must not be blank" }
            // Copied before validating, so what is checked is what is kept.
            val setup =
                GameSetup(
                    id = id,
                    name = name,
                    catalogId = catalogId,
                    lastTurn = lastTurn,
                    deployment = deployment.toList(),
                    reinforcements = reinforcements.toList(),
                    specials = specials.map { it.copy(effect = it.effect.ownCopy()) },
                    calendar = calendar,
                    firstTurn = firstTurn,
                    region = region?.toList(),
                    activeNations = activeNations?.toList(),
                    initialCityOwners = initialCityOwners.toMap(),
                    initialStatus = initialStatus.toMap(),
                    // City conditions keep their own copy of their cities (see ADR 0027).
                    victory = victory?.toList(),
                    description = description,
                )
            val issues = SetupValidator.validate(setup, catalog)
            if (issues.isNotEmpty()) throw InvalidSetupException(issues)
            return setup
        }
    }
}

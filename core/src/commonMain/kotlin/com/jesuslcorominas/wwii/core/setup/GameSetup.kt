package com.jesuslcorominas.wwii.core.setup

import com.jesuslcorominas.wwii.core.catalog.NationCatalog
import com.jesuslcorominas.wwii.core.map.TerritoryId
import com.jesuslcorominas.wwii.core.nation.NationId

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
            calendar == other.calendar

    override fun hashCode(): Int =
        listOf(id, name, catalogId, firstTurn, lastTurn, deployment, reinforcements, specials, calendar).hashCode()

    override fun toString(): String =
        "GameSetup($id, turns $firstTurn..$lastTurn, ${deployment.size} deployments, ${reinforcements.size} reinforcements, " +
            "${specials.size} specials)"

    companion object {
        /** Validates against [catalog] and builds a setup. Throws [InvalidSetupException] listing every problem. */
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
        ): GameSetup {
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
                )
            val issues = SetupValidator.validate(setup, catalog)
            if (issues.isNotEmpty()) throw InvalidSetupException(issues)
            return setup
        }
    }
}

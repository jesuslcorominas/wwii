package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.catalog.NationCatalog
import com.jesuslcorominas.mesademando.core.catalog.NationRole
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/** Checks a setup against its catalog and returns every problem found (empty when it is valid). */
internal object SetupValidator {
    private const val REINFORCEMENT = "reinforcement"
    private const val DEPLOYMENT = "deployment"
    private const val NATION_STATUS = "nationStatus"
    private const val CITY_OWNERS = "cityOwners"

    fun validate(
        setup: GameSetup,
        catalog: NationCatalog,
    ): List<SetupIssue> {
        val issues = mutableListOf<SetupIssue>()
        if (setup.catalogId != catalog.id) issues += SetupIssue.CatalogMismatch(setup.catalogId, catalog.id)
        if (!setup.hasValidTurns) issues += SetupIssue.InvalidTurnRange(setup.firstTurn, setup.lastTurn)

        if (setup.region?.isEmpty() == true) issues += SetupIssue.EmptyRegion
        issues += activeNationList(setup)
        issues += unknownNations(setup, catalog)
        issues += deploymentIssues(setup, catalog)
        issues += reinforcementIssues(setup, catalog)
        issues += specialIssues(setup, catalog)
        issues += catalogLimits(setup, catalog)
        issues += inactiveNations(setup)
        issues += statusIssues(setup)
        return issues
    }

    /** The list of active nations, when the setup has one, is not empty and does not repeat. */
    private fun activeNationList(setup: GameSetup): List<SetupIssue> {
        val active = setup.activeNations ?: return emptyList()
        if (active.isEmpty()) return listOf(SetupIssue.EmptyActiveNations)
        return active
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .map { SetupIssue.DuplicateActiveNation(it) }
    }

    /** Every nation the setup names, by the entry that names it, in the order of the document. */
    private fun namedNations(setup: GameSetup): List<Pair<NationId, String>> =
        setup.deployment.map { it.nation to DEPLOYMENT } +
            setup.reinforcements.map { it.nation to REINFORCEMENT } +
            setup.specials.flatMap { special -> nationsOf(special.effect).map { it to "special ${special.id}" } } +
            setup.initialStatus.keys.map { it to NATION_STATUS } +
            setup.initialCityOwners.values.map { it to CITY_OWNERS }

    /**
     * With a list of active nations, nothing in the setup can name a nation out of it. An empty list is
     * already a problem of its own, so it does not turn every entry into one.
     */
    private fun inactiveNations(setup: GameSetup): List<SetupIssue> {
        if (setup.activeNations.isNullOrEmpty()) return emptyList()
        return namedNations(setup)
            .distinct()
            .filter { (nation, _) -> !setup.isActive(nation) }
            .map { (nation, where) -> SetupIssue.InactiveNation(nation, where) }
    }

    /** A nation that starts neutral is not at war. */
    private fun statusIssues(setup: GameSetup): List<SetupIssue> =
        setup.initialStatus
            .filter { (_, status) -> status.side == Side.NEUTRAL && status.atWar }
            .keys
            .map { SetupIssue.NeutralAtWar(it) }

    private fun nationsOf(effect: SpecialEffect): List<NationId> =
        when (effect) {
            is SpecialEffect.DeferredEntry -> effect.nations.map { it.nation }
            is SpecialEffect.Volunteers -> listOf(effect.nation)
            is SpecialEffect.KeyCityBonus -> effect.bonuses.map { it.nation }
            is SpecialEffect.JoinSide -> listOf(effect.nation)
        }

    private fun referencedNations(setup: GameSetup): List<NationId> =
        setup.activeNations.orEmpty() + namedNations(setup).map { it.first }

    private fun unknownNations(
        setup: GameSetup,
        catalog: NationCatalog,
    ): List<SetupIssue> =
        referencedNations(setup).distinct().filter { it !in catalog }.map { SetupIssue.UnknownNation(it) }

    private fun countsIssue(
        where: String,
        nation: NationId,
        counts: CounterCounts,
    ): SetupIssue? = if (counts.hasNegative || counts.isEmpty) SetupIssue.InvalidCounts(where, nation, counts) else null

    private val GameSetup.hasValidTurns: Boolean get() = firstTurn >= 1 && lastTurn >= firstTurn

    /** Out of the turns of [setup]; not checked while the range itself is invalid. */
    private fun turnIssue(
        where: String,
        turn: Int,
        setup: GameSetup,
    ): SetupIssue? =
        if (setup.hasValidTurns && turn !in setup.firstTurn..setup.lastTurn) {
            SetupIssue.TurnOutOfRange(where, turn, setup.firstTurn, setup.lastTurn)
        } else {
            null
        }

    private fun deploymentIssues(
        setup: GameSetup,
        catalog: NationCatalog,
    ): List<SetupIssue> {
        val issues = mutableListOf<SetupIssue>()
        setup.deployment.mapNotNullTo(issues) { countsIssue(DEPLOYMENT, it.nation, it.counts) }
        setup.deployment
            .groupingBy { it.nation to it.territory }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .forEach { (nation, territory) -> issues += SetupIssue.DuplicateDeployment(nation, territory) }
        setup.deployment
            .map { it.nation }
            .distinct()
            .filter { catalog.nation(it)?.let { n -> n.lateEntry || n.offMap } == true }
            .forEach { issues += SetupIssue.NotDeployable(it) }
        return issues
    }

    private fun reinforcementIssues(
        setup: GameSetup,
        catalog: NationCatalog,
    ): List<SetupIssue> {
        val issues = mutableListOf<SetupIssue>()
        setup.reinforcements.forEach {
            turnIssue(REINFORCEMENT, it.turn, setup)?.let(issues::add)
            countsIssue(REINFORCEMENT, it.nation, it.counts)?.let(issues::add)
        }
        setup.reinforcements
            .groupingBy { it.turn to it.nation }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .forEach { (turn, nation) -> issues += SetupIssue.DuplicateReinforcement(turn, nation) }
        setup.reinforcements
            .map { it.nation }
            .distinct()
            .filter { catalog.nation(it)?.role == NationRole.NEUTRAL }
            .forEach { issues += SetupIssue.NeutralReinforcement(it) }
        return issues
    }

    private fun specialIssues(
        setup: GameSetup,
        catalog: NationCatalog,
    ): List<SetupIssue> {
        val issues = mutableListOf<SetupIssue>()
        setup.specials
            .groupingBy { it.id }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .forEach { issues += SetupIssue.DuplicateSpecial(it) }

        for (special in setup.specials) {
            val id = special.id
            val where = "special $id"
            when (val effect = special.effect) {
                is SpecialEffect.DeferredEntry -> {
                    if (effect.nations.isEmpty()) issues += SetupIssue.EmptySpecial(id)
                    for (deferred in effect.nations) {
                        turnIssue(where, deferred.turn, setup)?.let(issues::add)
                        if (deferred.nation in catalog && setup.deployedCountOf(deferred.nation).isEmpty) {
                            issues += SetupIssue.DeferredWithoutDeployment(id, deferred.nation)
                        }
                    }
                }

                is SpecialEffect.Volunteers -> {
                    turnIssue(where, effect.turn, setup)?.let(issues::add)
                    countsIssue(where, effect.nation, effect.counts)?.let(issues::add)
                    sideIssue(id, effect.nation, effect.side, setup, catalog)?.let(issues::add)
                }

                is SpecialEffect.KeyCityBonus -> {
                    if (effect.bonuses.isEmpty()) issues += SetupIssue.EmptySpecial(id)
                    for (bonus in effect.bonuses) {
                        countsIssue(where, bonus.nation, bonus.counts)?.let(issues::add)
                        val nationSide = setup.startingSideOf(bonus.nation, catalog)
                        if (nationSide != null && (nationSide != bonus.condition.side || nationSide == Side.NEUTRAL)) {
                            issues += SetupIssue.InvalidSide(id, bonus.nation, bonus.condition.side)
                        }
                    }
                }

                is SpecialEffect.JoinSide -> {
                    val conditionSide =
                        when (val condition = effect.condition) {
                            is SpecialCondition.ControlsCity -> condition.side
                        }
                    val issue =
                        sideIssue(id, effect.nation, effect.side, setup, catalog)
                            ?: if (conditionSide !=
                                effect.side
                            ) {
                                SetupIssue.InvalidSide(id, effect.nation, conditionSide)
                            } else {
                                null
                            }
                    issue?.let(issues::add)
                }
            }
        }
        issues += deferralAndVolunteerLimits(setup, catalog)
        return issues
    }

    /**
     * Across every special: a nation is deferred at most once, and all the volunteers taken from a
     * nation fit in its initial deployment.
     */
    private fun deferralAndVolunteerLimits(
        setup: GameSetup,
        catalog: NationCatalog,
    ): List<SetupIssue> {
        val effects = setup.specials.map { it.effect }
        val issues = mutableListOf<SetupIssue>()
        effects
            .filterIsInstance<SpecialEffect.DeferredEntry>()
            .flatMap { it.nations }
            .groupingBy { it.nation }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .forEach { issues += SetupIssue.DuplicateDeferral(it) }

        effects
            .filterIsInstance<SpecialEffect.Volunteers>()
            .filter { it.nation in catalog && !it.counts.hasNegative }
            .groupBy { it.nation }
            .forEach { (nation, volunteers) ->
                val deployed = setup.deployedCountOf(nation)
                // Summed as Long so that huge values in a file cannot overflow into a small total.
                val withheld =
                    CounterType.entries.associateWith { type ->
                        volunteers.sumOf { it.counts[type].toLong() }
                    }
                if (CounterType.entries.any { withheld.getValue(it) > deployed[it] }) {
                    fun capped(type: CounterType) = withheld.getValue(type).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    val counts =
                        CounterCounts(capped(CounterType.LAND), capped(CounterType.NAVAL), capped(CounterType.AIR))
                    issues += SetupIssue.WithheldExceedsDeployment(nation, counts, deployed)
                }
            }
        return issues
    }

    /** A nation can only be moved to a fighting side other than the one it starts on in the setup. */
    private fun sideIssue(
        id: SpecialId,
        nation: NationId,
        side: Side,
        setup: GameSetup,
        catalog: NationCatalog,
    ): SetupIssue? {
        val initial = setup.startingSideOf(nation, catalog) ?: return null
        val invalid = side == Side.NEUTRAL || side == initial
        return if (invalid) SetupIssue.InvalidSide(id, nation, side) else null
    }

    /** Worst case: base deployment and reinforcements plus every bonus of every special. */
    private fun catalogLimits(
        setup: GameSetup,
        catalog: NationCatalog,
    ): List<SetupIssue> {
        val bonuses =
            setup.specials
                .map { it.effect }
                .filterIsInstance<SpecialEffect.KeyCityBonus>()
                .flatMap { it.bonuses }
        val issues = mutableListOf<SetupIssue>()
        for (nation in catalog.nations) {
            val counts =
                setup.deploymentOf(nation.id).map { it.counts } +
                    setup.reinforcementsOf(nation.id).map { it.counts } +
                    bonuses.filter { it.nation == nation.id }.map { it.counts }
            for (type in CounterType.entries) {
                // Summed as Long so that huge values in a file cannot overflow into a small total.
                val required = counts.sumOf { it[type].toLong() }
                val available = catalog.countOf(nation.id, type)
                if (required > available) {
                    issues += SetupIssue.ExceedsCatalog(nation.id, type, required, available)
                }
            }
        }
        return issues
    }
}

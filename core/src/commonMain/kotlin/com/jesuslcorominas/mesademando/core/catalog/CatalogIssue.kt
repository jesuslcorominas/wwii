package com.jesuslcorominas.mesademando.core.catalog

import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/** A problem found while loading or validating a nation catalog. Each one carries a readable [message]. */
sealed class CatalogIssue {
    abstract val message: String

    override fun toString(): String = message

    data class UnsupportedFormatVersion(
        val found: Int,
        val supported: Int,
    ) : CatalogIssue() {
        override val message get() = "Unsupported catalog formatVersion $found (supported: $supported)"
    }

    data class MalformedDocument(
        val detail: String,
    ) : CatalogIssue() {
        override val message get() = "Malformed catalog document: $detail"
    }

    data object NoNations : CatalogIssue() {
        override val message get() = "The catalog has no nations"
    }

    data class DuplicateNation(
        val nation: NationId,
    ) : CatalogIssue() {
        override val message get() = "Nation $nation is declared more than once"
    }

    data class UnknownNation(
        val nation: NationId,
    ) : CatalogIssue() {
        override val message get() = "Counters reference unknown nation $nation"
    }

    data class DuplicateCounterEntry(
        val nation: NationId,
        val type: CounterType,
    ) : CatalogIssue() {
        override val message get() = "Counters of type ${type.name.lowercase()} for $nation are declared more than once"
    }

    data class NonPositiveCount(
        val nation: NationId,
        val type: CounterType,
        val count: Int,
    ) : CatalogIssue() {
        override val message get() = "Counter count for $nation ${type.name.lowercase()} must be positive, was $count"
    }

    /** More counters in one entry than [NationCatalog.MAX_COUNT]. */
    data class CountTooLarge(
        val nation: NationId,
        val type: CounterType,
        val count: Int,
    ) : CatalogIssue() {
        override val message get() =
            "Counter count for $nation ${type.name.lowercase()} must be at most ${NationCatalog.MAX_COUNT}, was $count"
    }

    /** A neutral nation must start on [Side.NEUTRAL], and only neutral nations can. */
    data class RoleSideMismatch(
        val nation: NationId,
        val role: NationRole,
        val side: Side,
    ) : CatalogIssue() {
        override val message get() =
            "Nation $nation has role ${role.name.lowercase()} but starts on side ${side.name.lowercase()}"
    }

    data class LateEntryNeutral(
        val nation: NationId,
    ) : CatalogIssue() {
        override val message get() = "Neutral nation $nation cannot have a late entry"
    }

    /** A neutral nation does not say which side it joins when a nation of [aggressor] attacks it. */
    data class MissingJoinSide(
        val nation: NationId,
        val aggressor: Side,
    ) : CatalogIssue() {
        override val message get() =
            "Neutral nation $nation does not say which side it joins when ${aggressor.name.lowercase()} attacks it"
    }

    /**
     * A row of the neutral table is impossible: the aggressor is not a belligerent side, or the nation
     * would join a neutral side or a side allied with its aggressor.
     */
    data class InvalidJoinSide(
        val nation: NationId,
        val aggressor: Side,
        val joins: Side,
    ) : CatalogIssue() {
        override val message get() =
            "Neutral nation $nation cannot join ${joins.name.lowercase()} when ${aggressor.name.lowercase()} attacks it"
    }

    /** Only neutral nations join a side when attacked; the rest already fight for one. */
    data class JoinSidesOnNonNeutral(
        val nation: NationId,
    ) : CatalogIssue() {
        override val message get() = "Nation $nation is not neutral and cannot have a table of sides to join"
    }

    data class MajorWithoutCounters(
        val nation: NationId,
    ) : CatalogIssue() {
        override val message get() = "Major nation $nation has no counters"
    }
}

/** Thrown when a catalog does not pass validation. Lists every [issues] found, not just the first. */
class InvalidCatalogException(
    val issues: List<CatalogIssue>,
) : IllegalArgumentException(
        "Invalid nation catalog (${issues.size} issue(s)):\n" + issues.joinToString("\n") { "- ${it.message}" },
    )

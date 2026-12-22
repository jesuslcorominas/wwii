package com.jesuslcorominas.mesademando.core.setup

/** A month of a year: [month] goes from 1 (January) to 12 (December). */
data class YearMonth(
    val year: Int,
    val month: Int,
) {
    init {
        require(month in 1..MONTHS) { "Month must be in 1..$MONTHS, was $month" }
    }

    /** The month [months] after this one. */
    fun plus(months: Int): YearMonth {
        val index = year * MONTHS + (month - 1) + months
        return YearMonth(index.floorDiv(MONTHS), index.mod(MONTHS) + 1)
    }

    companion object {
        const val MONTHS = 12
    }
}

/** The months a campaign turn covers, from [first] to [last], both included. */
data class TurnPeriod(
    val first: YearMonth,
    val last: YearMonth,
)

/**
 * The dates of a campaign: turn 1 starts in [start] and every turn lasts [monthsPerTurn] months. Turn 0,
 * the initial deployment, has no period. Part of the setup of each theater, like its turns.
 */
data class CampaignCalendar(
    val start: YearMonth,
    val monthsPerTurn: Int,
) {
    init {
        require(monthsPerTurn >= 1) { "A turn lasts at least one month, was $monthsPerTurn" }
    }

    /** Months [turn] covers. Throws [IllegalArgumentException] for turns before 1. */
    fun periodOf(turn: Int): TurnPeriod {
        require(turn >= 1) { "Only campaign turns have a period, was $turn" }
        val first = start.plus((turn - 1) * monthsPerTurn)
        return TurnPeriod(first, first.plus(monthsPerTurn - 1))
    }
}

package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.conquest.Conquest
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.victory.Victory
import java.io.File
import java.util.Locale
import java.util.stream.Collectors
import java.util.stream.LongStream
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Balance of the games of the data, the campaign and the scenarios: each one is played by the AI against itself
 * with many fixed seeds and both rulesets. No side may win more than [MAX_SHARE] of the games (a draw is no
 * victory), every game must end and the drawn games may not hide a side far ahead: in them, the coalition with
 * most counters in play has, on average, less than [MAX_DRAW_EDGE] times those of the one with fewest. It only plays with
 * `-Dwwii.balance=true`, which the `scenarioBalance` task sets: it is slow, so `check` leaves it out. It writes the
 * report to `build/reports/scenario-balance.md`.
 */
class ScenarioBalanceTest {
    private val enabled = System.getProperty("wwii.balance") == "true"
    private val seeds = System.getProperty("wwii.balanceSeeds")?.toLong() ?: SEEDS

    /** Only this game (the id of its setup), to iterate on one; all of them when it is not set. */
    private val only = System.getProperty("wwii.balanceScenario")

    /**
     * One game: its [result] and the [turn] it ended in, or, if the AI could not move it on, no result, the turn
     * it stopped in and [stopped], why. A finished game keeps, by coalition, its [counters] in play and its
     * objective [cities] at the end (see `Victory.breakdown`).
     */
    private class Game(
        val seed: Long,
        val result: GameResult?,
        val turn: Int,
        val stopped: String? = null,
        val counters: List<Int> = emptyList(),
        val cities: List<Int> = emptyList(),
    ) {
        /**
         * How far ahead the coalition with most counters in play is: its counters over those of the one with
         * fewest (at least one, so that a coalition without counters does not divide by zero).
         */
        val edge: Double get() = counters.max().toDouble() / counters.min().coerceAtLeast(1)
    }

    /** The games of one scenario with one preset. */
    private class Tally(
        val setup: GameSetup,
        val preset: RulesPreset,
        val games: List<Game>,
    ) {
        val label get() = "${setup.id}/${preset.id}"

        val unfinished get() = games.filter { it.result == null }

        /** Games won by [side] alone or with its allies. */
        fun winsOf(side: Side): Int = games.count { (it.result as? GameResult.Won)?.sides?.contains(side) == true }

        val draws get() = games.count { it.result is GameResult.Drawn }

        val drawReasons: Map<String, Int>
            get() =
                games
                    .mapNotNull { it.result as? GameResult.Drawn }
                    .groupingBy { it.reason.name }
                    .eachCount()
                    .toSortedMap()

        /** Mean [Game.edge] of the drawn games, or null without draws. */
        val meanDrawEdge: Double?
            get() =
                games
                    .filter { it.result is GameResult.Drawn }
                    .map { it.edge }
                    .takeIf { it.isNotEmpty() }
                    ?.average()

        /** Drawn games each coalition ended ahead in, by counters in play (a tie counts for none). */
        val drawLeaders: List<Int>
            get() {
                val drawn = games.filter { it.result is GameResult.Drawn }
                return coalitions.indices.map { i ->
                    drawn.count { game -> game.counters.withIndex().all { (j, c) -> j == i || game.counters[i] > c } }
                }
            }

        /** Mean, by coalition, of the counters in play (or the [cities]) at the end of the finished games. */
        fun meanAtEnd(cities: Boolean): List<Double> {
            val finished = games.filter { it.result != null }
            return coalitions.indices.map { i ->
                finished.map { (if (cities) it.cities else it.counters)[i] }.average()
            }
        }

        /** Finished games by the turn they ended in. */
        val endTurns: Map<Int, Int>
            get() =
                games
                    .filter { it.result != null }
                    .groupingBy { it.turn }
                    .eachCount()
                    .toSortedMap()

        val coalitions get() = Victory.coalitions(Europe1939AiWorld.context(setup, preset))

        val reasons: Map<String, Int>
            get() =
                games
                    .mapNotNull { it.result as? GameResult.Won }
                    .groupingBy { it.reason.name }
                    .eachCount()
                    .toSortedMap()

        /** Mean turn the finished games ended in. */
        val meanEndTurn get() = games.filter { it.result != null }.map { it.turn }.average()
    }

    @Test
    fun `no side wins too many games of any scenario and every game ends`() {
        if (!enabled) return
        // A balance that plays nothing would pass: a wrong game id or no seeds is an error.
        require(seeds > 0) { "wwii.balanceSeeds must be at least 1, not $seeds" }
        val setups = Europe1939AiWorld.setups.filter { only == null || it.id == only }
        require(setups.isNotEmpty()) {
            "No game with id $only; the data have ${Europe1939AiWorld.setups.map { it.id }}"
        }
        val tallies = setups.flatMap { setup -> Europe1939Rulesets.all.map { preset -> play(setup, preset) } }
        val report = report(tallies)
        File("build/reports").mkdirs()
        File("build/reports/scenario-balance.md").writeText(report)
        println(report)

        val problems =
            tallies.flatMap { tally ->
                val unfinished = tally.unfinished.map { "${tally.label}: seed ${it.seed} did not end (${it.stopped})" }
                val unbalanced =
                    sidesOf(tally)
                        .filter { tally.winsOf(it) > MAX_SHARE * tally.games.size }
                        .map { "${tally.label}: $it wins ${tally.winsOf(it)} of ${tally.games.size}" }
                val edge = tally.meanDrawEdge
                val hiddenEdge =
                    if (edge != null && edge >= MAX_DRAW_EDGE) {
                        listOf("${tally.label}: drawn games with a mean edge of ${ratio(edge)}")
                    } else {
                        emptyList()
                    }
                unfinished + unbalanced + hiddenEdge
            }
        assertEquals(emptyList(), problems)
    }

    private fun play(
        setup: GameSetup,
        preset: RulesPreset,
    ): Tally {
        val context = Europe1939AiWorld.context(setup, preset)
        // Every game is independent: the seed fixes its dice and the AI keeps no state between games.
        val games =
            LongStream
                .rangeClosed(1, seeds)
                .parallel()
                .mapToObj { seed -> gameOf(context, seed) }
                .collect(Collectors.toList())
        return Tally(setup, preset, games)
    }

    /** The game of [seed]. One the AI cannot move on is kept as unfinished, with the reason the player gives. */
    private fun gameOf(
        context: GameContext,
        seed: Long,
    ): Game =
        try {
            val end = Europe1939AiWorld.play(context, seed, HeuristicAi(AiProfiles.NORMAL)).end
            Game(seed, end.result, end.turn, counters = countersOf(context, end), cities = citiesOf(context, end))
        } catch (e: IllegalStateException) {
            val message = e.message.orEmpty()
            Game(
                seed,
                null,
                STOPPED_TURN
                    .find(message)
                    ?.groupValues
                    ?.get(1)
                    ?.toInt() ?: 0,
                message,
            )
        }

    private fun countersOf(
        context: GameContext,
        state: GameState,
    ): List<Int> = Victory.coalitions(context).map { Victory.countersInPlay(context, state, it) }

    private fun citiesOf(
        context: GameContext,
        state: GameState,
    ): List<Int> {
        val objectives = Victory.objectiveCities(context, state)
        return Victory.coalitions(context).map { coalition ->
            coalition.sumOf { Conquest.cityCount(state, it, objectives) }
        }
    }

    private fun sidesOf(tally: Tally): List<Side> =
        GameEngine(Europe1939AiWorld.context(tally.setup, tally.preset))
            .start(1)
            .turnOrder
            .sortedBy { it.ordinal }

    private fun report(tallies: List<Tally>): String =
        buildString {
            appendLine("# Equilibrio de las partidas")
            appendLine()
            appendLine(
                "IA NORMAL en todos los bandos, semillas 1 a $seeds, umbral ${percent(MAX_SHARE)} por bando " +
                    "(las tablas no son victoria) y ventaja media en tablas por debajo de ${ratio(MAX_DRAW_EDGE)}.",
            )
            appendLine()
            appendLine(
                "| Partida | Reglamento | Partidas | Victorias por bando | Tablas (motivo) | Sin terminar | " +
                    "Turno final medio | Motivos de victoria |",
            )
            appendLine("|---|---|---|---|---|---|---|---|")
            for (tally in tallies) {
                val total = tally.games.size
                val wins =
                    sidesOf(tally).joinToString(", ") { side ->
                        val count = tally.winsOf(side)
                        "${side.name.lowercase()} $count (${percent(count.toDouble() / total)})"
                    }
                val reasons = tally.reasons.entries.joinToString(", ") { (reason, count) -> "$reason $count" }
                val meanTurn = "%.1f".format(Locale.ROOT, tally.meanEndTurn)
                val drawReasons = tally.drawReasons.entries.joinToString(", ") { (reason, count) -> "$reason $count" }
                val draws =
                    "**${tally.draws} (${percent(tally.draws.toDouble() / total)})**" +
                        if (drawReasons.isEmpty()) "" else ": $drawReasons"
                appendLine(
                    "| ${tally.setup.id} | ${tally.preset.id} | $total | $wins | $draws | " +
                        "${tally.unfinished.size} | $meanTurn | $reasons |",
                )
            }
            appendLine()
            appendLine("## Final de partida")
            appendLine()
            appendLine(
                "Medias por coalición en las partidas terminadas. Ventaja: fichas en juego de la coalición con más " +
                    "entre las de la que menos, de media en las tablas, y cuántas tablas acaba por delante cada " +
                    "coalición. Ciudades: las objetivo de la partida o, " +
                    "si no tiene, todas las del mapa.",
            )
            appendLine()
            appendLine(
                "| Partida | Reglamento | Fichas en juego | Ciudades | Ventaja en tablas | Turno final (partidas) |",
            )
            appendLine("|---|---|---|---|---|---|")
            for (tally in tallies) {
                val names = tally.coalitions.map { coalition -> coalition.joinToString("+") { it.name.lowercase() } }

                fun means(cities: Boolean) =
                    names.zip(tally.meanAtEnd(cities)).joinToString(", ") { (name, mean) ->
                        "$name ${"%.1f".format(Locale.ROOT, mean)}"
                    }
                val leaders = names.zip(tally.drawLeaders).joinToString(", ") { (name, count) -> "$name $count" }
                val edge = tally.meanDrawEdge?.let { "${ratio(it)} (por delante: $leaders)" } ?: "-"
                val turns = tally.endTurns.entries.joinToString(", ") { (turn, count) -> "t$turn: $count" }
                appendLine(
                    "| ${tally.setup.id} | ${tally.preset.id} | ${means(false)} | ${means(true)} | $edge | $turns |",
                )
            }
            val unfinished = tallies.flatMap { tally -> tally.unfinished.map { tally to it } }
            appendLine()
            appendLine("## Partidas sin terminar")
            appendLine()
            if (unfinished.isEmpty()) {
                appendLine("Ninguna.")
            } else {
                appendLine("| Partida | Reglamento | Semilla | Turno | Causa |")
                appendLine("|---|---|---|---|---|")
                for ((tally, game) in unfinished) {
                    appendLine(
                        "| ${tally.setup.id} | ${tally.preset.id} | ${game.seed} | ${game.turn} | ${game.stopped} |",
                    )
                }
            }
        }

    private fun percent(share: Double) = "%.0f %%".format(Locale.ROOT, share * 100)

    private fun ratio(value: Double) = "%.2fx".format(Locale.ROOT, value)

    private companion object {
        const val SEEDS = 100L
        const val MAX_SHARE = 0.65
        const val MAX_DRAW_EDGE = 1.5

        /** The turn in the message of a game the AI stopped in (`Europe1939AiWorld.play`). */
        val STOPPED_TURN = Regex("""turn=(\d+)""")
    }
}

package com.jesuslcorominas.wwii.core.ai

import com.jesuslcorominas.wwii.core.game.GameContext
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.GameResult
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.wwii.core.ruleset.RulesPreset
import com.jesuslcorominas.wwii.core.setup.GameSetup
import java.io.File
import java.util.Locale
import java.util.stream.Collectors
import java.util.stream.LongStream
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Balance of the scenarios of the data: each one is played by the AI against itself with many fixed seeds and
 * both rulesets. No side may win more than [MAX_SHARE] of the games, and every game must end. It only plays with
 * `-Dwwii.balance=true`, which the `scenarioBalance` task sets: it is slow, so `check` leaves it out. It writes the
 * report to `build/reports/scenario-balance.md`.
 */
class ScenarioBalanceTest {
    private val enabled = System.getProperty("wwii.balance") == "true"
    private val seeds = System.getProperty("wwii.balanceSeeds")?.toLong() ?: SEEDS

    /** Only this scenario, to iterate on one; all of them when it is not set. */
    private val only = System.getProperty("wwii.balanceScenario")

    /**
     * One game: its [result] and the [turn] it ended in, or, if the AI could not move it on, no result, the turn
     * it stopped in and [stopped], why.
     */
    private class Game(
        val seed: Long,
        val result: GameResult?,
        val turn: Int,
        val stopped: String? = null,
    )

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
        // A balance that plays nothing would pass: a wrong scenario id or no seeds is an error.
        require(seeds > 0) { "wwii.balanceSeeds must be at least 1, not $seeds" }
        val scenarios = Europe1939AiWorld.scenarios.filter { only == null || it.id == only }
        require(scenarios.isNotEmpty()) {
            "No scenario with id $only; the data have ${Europe1939AiWorld.scenarios.map { it.id }}"
        }
        val tallies = scenarios.flatMap { setup -> Europe1939Rulesets.all.map { preset -> play(setup, preset) } }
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
                unfinished + unbalanced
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
            Game(seed, end.result, end.turn)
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

    private fun sidesOf(tally: Tally): List<Side> =
        GameEngine(Europe1939AiWorld.context(tally.setup, tally.preset))
            .start(1)
            .turnOrder
            .sortedBy { it.ordinal }

    private fun report(tallies: List<Tally>): String =
        buildString {
            appendLine("# Equilibrio de los escenarios")
            appendLine()
            appendLine("IA NORMAL en todos los bandos, semillas 1 a $seeds, umbral ${percent(MAX_SHARE)} por bando.")
            appendLine()
            appendLine(
                "| Escenario | Reglamento | Partidas | Victorias por bando | Empates | Sin terminar | Turno final medio | Motivos |",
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
                appendLine(
                    "| ${tally.setup.id} | ${tally.preset.id} | $total | $wins | ${tally.draws} | " +
                        "${tally.unfinished.size} | $meanTurn | $reasons |",
                )
            }
            val unfinished = tallies.flatMap { tally -> tally.unfinished.map { tally to it } }
            appendLine()
            appendLine("## Partidas sin terminar")
            appendLine()
            if (unfinished.isEmpty()) {
                appendLine("Ninguna.")
            } else {
                appendLine("| Escenario | Reglamento | Semilla | Turno | Causa |")
                appendLine("|---|---|---|---|---|")
                for ((tally, game) in unfinished) {
                    appendLine(
                        "| ${tally.setup.id} | ${tally.preset.id} | ${game.seed} | ${game.turn} | ${game.stopped} |",
                    )
                }
            }
        }

    private fun percent(share: Double) = "%.0f %%".format(Locale.ROOT, share * 100)

    private companion object {
        const val SEEDS = 100L
        const val MAX_SHARE = 0.65

        /** The turn in the message of a game the AI stopped in (`Europe1939AiWorld.play`). */
        val STOPPED_TURN = Regex("""turn=(\d+)""")
    }
}

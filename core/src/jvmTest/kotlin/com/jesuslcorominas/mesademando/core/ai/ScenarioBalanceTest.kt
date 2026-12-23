package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.conquest.Conquest
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityKind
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
 * with many fixed seeds and both rulesets. It only plays with `-Dwwii.balance=true`, which the `scenarioBalance`
 * task sets: it is slow, so `check` leaves it out. It writes the report to `build/reports/scenario-balance.md`.
 *
 * - **Campaign:** [CAMPAIGN_SEEDS] seeds and three AI matchups ([MATCHUPS]: normal against normal, a hard axis, hard
 *   allies). In every matchup no side wins more than [MAX_SHARE], every game ends and the ruleset meets its own
 *   [CAMPAIGN_CRITERIA] (share of each coalition and of draws). The drawn games may not hide a coalition far ahead in
 *   objective cities, but only when they are more than [EDGE_FROM_DRAWS] of the games: with few draws the mean is
 *   noise, and with goals of different size a lead in counters says little.
 * - **Scenarios:** [SCENARIO_SEEDS] seeds, normal against normal, no side above [MAX_SHARE] (but for the known
 *   [SHARE_EXCEPTIONS]), every game ends and the drawn games with a mean lead in counters below [MAX_DRAW_EDGE].
 *
 * `-PbalanceSeeds` changes the seeds of both; `-PbalanceScenario` plays one game only.
 */
class ScenarioBalanceTest {
    private val enabled = System.getProperty("wwii.balance") == "true"
    private val seedsOverride = System.getProperty("wwii.balanceSeeds")?.toLong()

    /** Only this game (the id of its setup), to iterate on one; all of them when it is not set. */
    private val only = System.getProperty("wwii.balanceScenario")

    /**
     * The AI level of each side in a set of games. An [informative] one goes into the report but the criteria
     * do not apply to it (only that every game ends).
     */
    private class Matchup(
        val id: String,
        val label: String,
        val profiles: Map<Side, AiProfile>,
        val informative: Boolean = false,
    ) {
        /** One player that plays each side with its own level. */
        fun player(): AiPlayer {
            val players = profiles.mapValues { (_, profile) -> HeuristicAi(profile) }
            val normal = HeuristicAi(AiProfiles.NORMAL)
            return AiPlayer { context, state -> (players[state.activeSide] ?: normal).playPhase(context, state) }
        }
    }

    /** What the campaign of one ruleset has to meet, in every matchup unless said otherwise. */
    private class Criteria(
        /** Least share of the games each coalition wins. */
        val minShare: Double? = null,
        /** Share of the games each coalition wins with normal against normal. */
        val normalBand: ClosedFloatingPointRange<Double>? = null,
        /** Most share of drawn games. */
        val maxDraws: Double,
    )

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
        /** How far ahead the coalition with most counters in play is over the one with fewest (at least one). */
        val counterEdge: Double get() = counters.max().toDouble() / counters.min().coerceAtLeast(1)

        /** How far ahead the coalition with most objective cities is over the one with fewest (at least one). */
        val cityEdge: Double get() = cities.max().toDouble() / cities.min().coerceAtLeast(1)
    }

    /** The games of one setup with one preset and one matchup. */
    private class Tally(
        val setup: GameSetup,
        val preset: RulesPreset,
        val matchup: Matchup,
        val campaign: Boolean,
        val games: List<Game>,
    ) {
        val label get() = "${setup.id}/${preset.id}/${matchup.id}"

        val context get() = Europe1939AiWorld.context(setup, preset)

        val unfinished get() = games.filter { it.result == null }

        val coalitions: List<List<Side>> get() = Victory.coalitions(context)

        /** Games won by [coalition] (its sides win together). */
        fun winsOf(coalition: List<Side>): Int =
            games.count { game -> (game.result as? GameResult.Won)?.sides?.any { it in coalition } == true }

        fun shareOf(coalition: List<Side>): Double = winsOf(coalition).toDouble() / games.size

        val draws get() = games.count { it.result is GameResult.Drawn }

        val drawShare get() = draws.toDouble() / games.size

        val drawReasons: Map<String, Int>
            get() =
                games
                    .mapNotNull { it.result as? GameResult.Drawn }
                    .groupingBy { it.reason.name }
                    .eachCount()
                    .toSortedMap()

        private val drawn get() = games.filter { it.result is GameResult.Drawn }

        /** Mean lead of the drawn games, in objective cities for the campaign and in counters for a scenario. */
        val meanDrawEdge: Double?
            get() =
                drawn
                    .map { if (campaign) it.cityEdge else it.counterEdge }
                    .takeIf { it.isNotEmpty() }
                    ?.average()

        /** Drawn games each coalition ended ahead in, by the measure of [meanDrawEdge] (a tie counts for none). */
        val drawLeaders: List<Int>
            get() =
                coalitions.indices.map { i ->
                    drawn.count { game ->
                        val values = if (campaign) game.cities else game.counters
                        values.withIndex().all { (j, c) -> j == i || values[i] > c }
                    }
                }

        /** Mean, by coalition, of the counters in play (or the [cities]) at the end of the finished games. */
        fun meanAtEnd(cities: Boolean): List<Double> {
            val finished = games.filter { it.result != null }
            return coalitions.indices.map { i ->
                finished.map { (if (cities) it.cities else it.counters)[i] }.average()
            }
        }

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
        require(
            seedsOverride == null || seedsOverride > 0,
        ) { "wwii.balanceSeeds must be at least 1, not $seedsOverride" }
        val setups = Europe1939AiWorld.setups.filter { only == null || it.id == only }
        require(setups.isNotEmpty()) {
            "No game with id $only; the data have ${Europe1939AiWorld.setups.map { it.id }}"
        }
        val tallies =
            setups.flatMap { setup ->
                val campaign = isCampaign(setup)
                val matchups = if (campaign) MATCHUPS + INFORMATIVE_MATCHUPS else MATCHUPS.take(1)
                Europe1939Rulesets.all.flatMap { preset -> matchups.map { play(setup, preset, it, campaign) } }
            }
        val report = report(tallies)
        File("build/reports").mkdirs()
        File("build/reports/scenario-balance.md").writeText(report)
        println(report)

        assertEquals(emptyList(), tallies.flatMap(::problemsOf))
    }

    private fun problemsOf(tally: Tally): List<String> {
        val unfinished = tally.unfinished.map { "${tally.label}: seed ${it.seed} did not end (${it.stopped})" }
        if (tally.matchup.informative) return unfinished
        val names = tally.coalitions.map(::nameOf)
        val tooMany =
            tally.coalitions
                .filter { tally.shareOf(it) > MAX_SHARE && !isShareException(tally) }
                .map { "${tally.label}: ${nameOf(it)} wins ${tally.winsOf(it)} of ${tally.games.size}" }
        val edge = tally.meanDrawEdge
        val edgeApplies = !tally.campaign || tally.drawShare > EDGE_FROM_DRAWS
        val hiddenEdge =
            if (edgeApplies && edge != null && edge >= MAX_DRAW_EDGE) {
                listOf("${tally.label}: drawn games with a mean edge of ${ratio(edge)}")
            } else {
                emptyList()
            }
        val criteria = if (tally.campaign) CAMPAIGN_CRITERIA[tally.preset.id] else null
        val campaign =
            if (criteria == null) {
                emptyList()
            } else {
                val few =
                    criteria.minShare
                        ?.let { min ->
                            tally.coalitions.zip(names).filter { (c, _) -> tally.shareOf(c) < min }.map { (c, name) ->
                                "${tally.label}: $name wins ${percent(tally.shareOf(c))}, below ${percent(min)}"
                            }
                        }.orEmpty()
                val band = criteria.normalBand?.takeIf { tally.matchup === MATCHUPS.first() }
                val outOfBand =
                    band
                        ?.let {
                            tally.coalitions
                                .zip(names)
                                .filter { (c, _) ->
                                    tally.shareOf(c) !in band
                                }.map { (c, name) ->
                                    "${tally.label}: $name wins ${percent(tally.shareOf(c))}, outside " +
                                        "${percent(band.start)}-${percent(band.endInclusive)}"
                                }
                        }.orEmpty()
                val draws =
                    if (tally.drawShare > criteria.maxDraws) {
                        listOf("${tally.label}: ${percent(tally.drawShare)} draws, above ${percent(criteria.maxDraws)}")
                    } else {
                        emptyList()
                    }
                few + outOfBand + draws
            }
        return unfinished + tooMany + hiddenEdge + campaign
    }

    /** Whether [tally] is a known exception to [MAX_SHARE] (see [SHARE_EXCEPTIONS]); only that criterion. */
    private fun isShareException(tally: Tally): Boolean = (tally.setup.id to tally.preset.id) in SHARE_EXCEPTIONS

    /** The whole campaign: from turn 1, on the whole map, with every nation. */
    private fun isCampaign(setup: GameSetup) =
        setup.firstTurn == 1 && setup.region == null && setup.activeNations == null

    private fun play(
        setup: GameSetup,
        preset: RulesPreset,
        matchup: Matchup,
        campaign: Boolean,
    ): Tally {
        val context = Europe1939AiWorld.context(setup, preset)
        val seeds = seedsOverride ?: if (campaign) CAMPAIGN_SEEDS else SCENARIO_SEEDS
        // Every game is independent: the seed fixes its dice and the AI keeps no state between games.
        val games =
            LongStream
                .rangeClosed(1, seeds)
                .parallel()
                .mapToObj { seed -> gameOf(context, seed, matchup) }
                .collect(Collectors.toList())
        return Tally(setup, preset, matchup, campaign, games)
    }

    /** The game of [seed]. One the AI cannot move on is kept as unfinished, with the reason the player gives. */
    private fun gameOf(
        context: GameContext,
        seed: Long,
        matchup: Matchup,
    ): Game =
        try {
            val end = Europe1939AiWorld.play(context, seed, matchup.player()).end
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

    private fun nameOf(coalition: List<Side>) = coalition.joinToString("+") { it.name.lowercase() }

    /** Which cities the shares of [tally] are counted on, in words. */
    private fun objectivesOf(tally: Tally): String {
        val context = tally.context
        val state = GameEngine(context).start(1)
        val objectives = Victory.objectiveCities(context, state).toSet()
        val capitals =
            context.map.hexes
                .mapNotNull { hex -> hex.city?.takeIf { it.kind == CityKind.NATIONAL_CAPITAL }?.id }
                .toSet()
        val all = state.cityOwners.keys
        return when (objectives) {
            capitals -> "las ${objectives.size} capitales nacionales"
            all -> "todas las ciudades del mapa (${objectives.size})"
            else -> "${objectives.size} ciudades objetivo"
        }
    }

    private fun report(tallies: List<Tally>): String =
        buildString {
            appendLine("# Equilibrio de las partidas")
            appendLine()
            appendLine(
                "Campaña: semillas 1 a ${seedsOverride ?: CAMPAIGN_SEEDS} por reglamento y combinación de IA " +
                    "(${MATCHUPS.joinToString(", ") { it.label }}; informativas, sin criterio: " +
                    "${INFORMATIVE_MATCHUPS.joinToString(", ") { it.label }}, con un bando que arriesga más " +
                    "(probabilidad mínima ${percent(AGGRESSIVE.minAttackOdds)} con retirada y bajas propias " +
                    "a ${"%.1f".format(Locale.ROOT, AGGRESSIVE.lossAversion)} cuando el perdedor queda eliminado)). " +
                    "Escenarios: semillas 1 a " +
                    "${seedsOverride ?: SCENARIO_SEEDS}, IA normal en todos los bandos. Umbral de " +
                    "${percent(MAX_SHARE)} por bando (las tablas no son victoria).",
            )
            appendLine()
            appendLine(
                "| Partida | Reglamento | IA | Partidas | Victorias por coalición | Tablas (motivo) | Sin terminar | " +
                    "Turno final medio | Motivos de victoria |",
            )
            appendLine("|---|---|---|---|---|---|---|---|---|")
            for (tally in tallies) {
                val total = tally.games.size
                val wins =
                    tally.coalitions.joinToString(", ") { coalition ->
                        val count = tally.winsOf(coalition)
                        "${nameOf(coalition)} $count (${percent(count.toDouble() / total)})"
                    }
                val reasons = tally.reasons.entries.joinToString(", ") { (reason, count) -> "$reason $count" }
                val meanTurn = "%.1f".format(Locale.ROOT, tally.meanEndTurn)
                val drawReasons = tally.drawReasons.entries.joinToString(", ") { (reason, count) -> "$reason $count" }
                val draws =
                    "**${tally.draws} (${percent(tally.drawShare)})**" +
                        if (drawReasons.isEmpty()) "" else ": $drawReasons"
                val exception = if (isShareException(tally)) " (excepción conocida al umbral)" else ""
                appendLine(
                    "| ${tally.setup.id} | ${tally.preset.id} | ${tally.matchup.label} | $total | $wins$exception | " +
                        "$draws | ${tally.unfinished.size} | $meanTurn | $reasons |",
                )
            }
            appendLine()
            appendLine("## Final de partida")
            appendLine()
            appendLine(
                "Medias por coalición en las partidas terminadas. Ciudades: el reparto se cuenta sobre las ciudades " +
                    "de la columna «Reparto sobre» (las de la primera condición de mayoría del reglamento o del " +
                    "escenario, o todas las del mapa si no tiene). Ventaja en tablas: coalición con más entre la que " +
                    "menos, de media en las tablas; en la campaña se mide en ciudades objetivo y solo se exige " +
                    "(por debajo de ${ratio(
                        MAX_DRAW_EDGE,
                    )}) con más del ${percent(EDGE_FROM_DRAWS)} de tablas; en los " +
                    "escenarios se mide en fichas en juego y se exige siempre.",
            )
            appendLine()
            appendLine(
                "| Partida | Reglamento | IA | Reparto sobre | Fichas en juego | Ciudades | Ventaja en tablas |",
            )
            appendLine("|---|---|---|---|---|---|---|")
            for (tally in tallies) {
                val names = tally.coalitions.map(::nameOf)

                fun means(cities: Boolean) =
                    names.zip(tally.meanAtEnd(cities)).joinToString(", ") { (name, mean) ->
                        "$name ${"%.1f".format(Locale.ROOT, mean)}"
                    }
                val leaders = names.zip(tally.drawLeaders).joinToString(", ") { (name, count) -> "$name $count" }
                val measure = if (tally.campaign) "ciudades" else "fichas"
                val edge = tally.meanDrawEdge?.let { "${ratio(it)} en $measure (por delante: $leaders)" } ?: "-"
                appendLine(
                    "| ${tally.setup.id} | ${tally.preset.id} | ${tally.matchup.label} | ${objectivesOf(tally)} | " +
                        "${means(false)} | ${means(true)} | $edge |",
                )
            }
            val unfinished = tallies.flatMap { tally -> tally.unfinished.map { tally to it } }
            appendLine()
            appendLine("## Partidas sin terminar")
            appendLine()
            if (unfinished.isEmpty()) {
                appendLine("Ninguna.")
            } else {
                appendLine("| Partida | Reglamento | IA | Semilla | Turno | Causa |")
                appendLine("|---|---|---|---|---|---|")
                for ((tally, game) in unfinished) {
                    appendLine(
                        "| ${tally.setup.id} | ${tally.preset.id} | ${tally.matchup.label} | ${game.seed} | " +
                            "${game.turn} | ${game.stopped} |",
                    )
                }
            }
        }

    private fun percent(share: Double) = "%.0f %%".format(Locale.ROOT, share * 100)

    private fun ratio(value: Double) = "%.2fx".format(Locale.ROOT, value)

    private companion object {
        const val CAMPAIGN_SEEDS = 300L
        const val SCENARIO_SEEDS = 300L
        const val MAX_SHARE = 0.65

        /**
         * Games and rulesets (setup id, preset id) whose share above [MAX_SHARE] is known and does not fail the
         * test; every other criterion still applies, and the report marks the row. France 1940 with the advanced
         * rules gives the western allies 67 % with 300 seeds, with or without the AI of the classic rules: its
         * data are to be recalibrated (jesuslcorominas/wwii#153).
         */
        val SHARE_EXCEPTIONS = setOf("francia-1940" to Europe1939Rulesets.ADVANCED)
        const val MAX_DRAW_EDGE = 1.5
        const val EDGE_FROM_DRAWS = 0.30

        val MATCHUPS =
            listOf(
                Matchup("nn", "normal contra normal", emptyMap()),
                Matchup("axis-hard", "Eje difícil", mapOf(Side.AXIS to AiProfiles.HARD)),
                Matchup(
                    "allies-hard",
                    "Aliados difíciles",
                    mapOf(Side.WESTERN_ALLIES to AiProfiles.HARD, Side.USSR to AiProfiles.HARD),
                ),
            )

        /** A level that takes more risks than the normal one, whatever the combat system. */
        val AGGRESSIVE = AiProfiles.NORMAL.copy(id = "aggressive", minAttackOdds = 0.45, lossAversion = 0.6)

        /** Matchups of the campaign shown in the report without criteria: one side takes more risks. */
        val INFORMATIVE_MATCHUPS =
            listOf(
                Matchup("axis-aggressive", "Eje agresivo (informativa)", mapOf(Side.AXIS to AGGRESSIVE), true),
                Matchup(
                    "allies-aggressive",
                    "Aliados agresivos (informativa)",
                    mapOf(Side.WESTERN_ALLIES to AGGRESSIVE, Side.USSR to AGGRESSIVE),
                    true,
                ),
            )

        /** The campaign criteria of each ruleset, by preset id. */
        val CAMPAIGN_CRITERIA =
            mapOf(
                Europe1939Rulesets.CLASSIC to Criteria(minShare = 0.20, maxDraws = 0.45),
                Europe1939Rulesets.ADVANCED to Criteria(normalBand = 0.30..0.55, maxDraws = 0.25),
            )

        /** The turn in the message of a game the AI stopped in (`Europe1939AiWorld.play`). */
        val STOPPED_TURN = Regex("""turn=(\d+)""")
    }
}

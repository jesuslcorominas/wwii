package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.diplomacy.WarEntryCause
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.EngineEvent
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.ReplayResult
import com.jesuslcorominas.mesademando.core.game.SavedGame
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Whole games of the AI against itself with the real data: each ends, replays to the same state, never
 * brings a scheduled entry forward, and its turns are timed. Each game is played once per run.
 */
class Europe1939AiGameTest {
    private val seed = 1939L

    @Test
    fun `a classic game played by the AI for every side reaches its end and replays`() {
        checkGame(Europe1939Rulesets.classic)
    }

    @Test
    fun `an advanced game played by the AI for every side reaches its end and replays`() {
        checkGame(Europe1939Rulesets.advanced)
    }

    @Test
    fun `every predefined level plays a whole classic game`() {
        for (profile in AiProfiles.all) {
            val played = Europe1939AiWorld.game(Europe1939Rulesets.classic, seed, profile)
            println("europe-1939-classic/${profile.id}: ${played.summary()}")
            assertNotNull(played.end.result, profile.id)
            assertPlays(played, profile.id)
            assertReplays(Europe1939Rulesets.classic, played)
        }
    }

    @Test
    fun `the easy level plays differently from the normal one`() {
        val easy = Europe1939AiWorld.game(Europe1939Rulesets.classic, seed, AiProfiles.EASY)
        val normal = Europe1939AiWorld.game(Europe1939Rulesets.classic, seed, AiProfiles.NORMAL)
        assertNotEquals(normal.actions, easy.actions)
    }

    @Test
    fun `the same seed and level give the same actions, another seed other actions`() {
        val context = Europe1939AiWorld.context(Europe1939Rulesets.advanced)
        val full = Europe1939AiWorld.game(Europe1939Rulesets.advanced, seed, AiProfiles.NORMAL)
        val again = Europe1939AiWorld.play(context, seed, HeuristicAi(AiProfiles.NORMAL), maxTurns = 3)
        assertEquals(full.actions.take(again.actions.size), again.actions)
        val other = Europe1939AiWorld.play(context, seed + 1, HeuristicAi(AiProfiles.NORMAL), maxTurns = 3)
        assertNotEquals(again.actions, other.actions)
    }

    /**
     * The easy level draws from its own generator. Along a game: in the phases that throw no dice its draws
     * leave the game's generator where it was, and in a combat phase where it chooses the same first attack
     * as the normal level, both throw the same dice.
     */
    @Test
    fun `the level's own draws never touch the game's dice`() {
        val preset = Europe1939Rulesets.classic
        val context = Europe1939AiWorld.context(preset)
        val engine = GameEngine(context)
        val easy = HeuristicAi(AiProfiles.EASY)
        val normal = HeuristicAi(AiProfiles.NORMAL)
        val game = Europe1939AiWorld.game(preset, seed, AiProfiles.NORMAL)
        var state = game.start
        var phaseStart = true
        var quietPhases = 0
        var sameAttacks = 0
        for (action in game.actions) {
            if (phaseStart && !state.isOver) {
                val byEasy = easy.playPhase(context, state)
                if (state.phase == StandardRuleset.COMBAT) {
                    val byNormal = normal.playPhase(context, state)
                    val first = byNormal.actions.first()
                    if (first is GameAction.DeclareCombat && byEasy.actions.first() == first) {
                        assertEquals(firstDice(byNormal.events), firstDice(byEasy.events))
                        sameAttacks++
                    }
                } else if (state.phase != StandardRuleset.END) {
                    // Everything but the closing EndPhase, which may throw the initiative of a new turn.
                    val beforeClosing = engine.replay(state, byEasy.actions.dropLast(1))
                    assertEquals(state.rng, assertIs<ReplayResult.Completed>(beforeClosing).state.rng)
                    quietPhases++
                }
            }
            state = assertIs<ActionResult.Applied>(engine.apply(state, action)).state
            phaseStart = action is GameAction.EndPhase
        }
        assertTrue(quietPhases > 0, "phases without dice checked: $quietPhases")
        assertTrue(sameAttacks > 0, "combat phases with the same first attack: $sameAttacks")
    }

    private fun firstDice(events: List<GameEvent>) = events.filterIsInstance<EngineEvent.DiceRolled>().first()

    private fun checkGame(preset: RulesPreset) {
        val played = Europe1939AiWorld.game(preset, seed, AiProfiles.NORMAL)
        println("${preset.id}: ${played.summary()}")
        assertNotNull(played.end.result)
        assertPlays(played, preset.id)
        assertReplays(preset, played)
        val context = Europe1939AiWorld.context(preset)
        val scheduled =
            context.ruleset.config.warEntry.delayed
                .map { it.nation }
                .toSet()
        val forced =
            played.events
                .filterIsInstance<DiplomacyEvent.NationEnteredWar>()
                .filter { it.nation in scheduled && it.cause is WarEntryCause.Attacked }
        assertEquals(emptyList(), forced)
        // A loose guard: the real bound is the budget of work. Five times the mobile goal, on the JVM.
        val slowest = played.turnNanos.max()
        assertTrue(slowest < TURN_GUARD_NANOS, "slowest turn: ${slowest / NANOS_PER_MS} ms")
    }

    /**
     * The AI really plays: it moves, attacks and places reinforcements, not just closes phases. A player that
     * only closed phases would still reach the end and replay.
     */
    private fun assertPlays(
        played: Europe1939AiWorld.Played,
        label: String,
    ) {
        val moves = played.actions.count { it is GameAction.MoveCounter }
        val attacks = played.actions.count { it is GameAction.DeclareCombat }
        val reinforcements =
            played.actions.indices.count { i ->
                played.actions[i] is GameAction.PlaceCounter && played.actionTurns[i] >= 1
            }
        assertTrue(moves >= MIN_MOVES, "$label: $moves moves, at least $MIN_MOVES expected")
        assertTrue(attacks >= MIN_ATTACKS, "$label: $attacks attacks, at least $MIN_ATTACKS expected")
        assertTrue(
            reinforcements >= MIN_REINFORCEMENTS,
            "$label: $reinforcements counters placed from turn 1, at least $MIN_REINFORCEMENTS expected",
        )
    }

    private fun assertReplays(
        preset: RulesPreset,
        played: Europe1939AiWorld.Played,
    ) {
        val context = Europe1939AiWorld.context(preset)
        val saved = SavedGame(played.start, played.actions)
        val decoded = GameJson.decodeSavedGame(GameJson.encodeSavedGame(saved))
        val replayed = assertIs<ReplayResult.Completed>(GameEngine(context).replay(decoded))
        assertEquals(GameJson.encodeState(played.end), GameJson.encodeState(replayed.state))
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
        const val TURN_GUARD_NANOS = 10_000L * NANOS_PER_MS

        // Floors for a whole game with seed 1939, well below what the AI does so that tuning it does not break
        // them, and far above zero so that a passive player fails. Observed when they were set, from the
        // lowest to the highest of the classic levels and the advanced normal game: 438 to 850 moves, 69 to 112
        // attacks and about 60 counters placed from turn 1 (the rest of the placements are the deployment).
        const val MIN_MOVES = 150
        const val MIN_ATTACKS = 25
        const val MIN_REINFORCEMENTS = 20
    }
}

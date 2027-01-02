package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.SampleCampaign
import com.jesuslcorominas.mesademando.ui.gamedata.DataNames
import kotlinx.coroutines.runBlocking

/** Real games of Europe 1939 with both presets, at the movement or combat phase of the first side of turn 1. */
object RealGames {
    const val CLASSIC = "europe-1939-classic"
    const val ADVANCED = "europe-1939-advanced"

    private val contexts = HashMap<String, GameContext>()

    /** The data named in [language], as they are when there are no names in it. */
    fun context(
        ruleset: String,
        language: String = "",
    ): GameContext =
        contexts.getOrPut("$ruleset $language") {
            val names = TestData.nameFiles[language]?.let(DataNames::decode)
            val ids = SampleCampaign.ids.copy(ruleset = ruleset)
            runBlocking { BoardData.load(ids, names) { RealData.read(it) } }.context
        }

    /** The game started with [seed] and deployed, played up to the movement phase of the first side. */
    fun atMovement(
        ruleset: String,
        seed: Long = SampleCampaign.SEED,
        language: String = "",
    ): Pair<GameContext, GameState> {
        val context = context(ruleset, language)
        var state = AutoDeployment.start(context, seed)
        val engine = GameEngine(context)
        while (state.phase != StandardRuleset.MOVEMENT) {
            val result = engine.apply(state, GameAction.EndPhase(state.activeSide))
            state = (result as ActionResult.Applied).state
        }
        return context to state
    }

    /**
     * The game of [atMovement] played into the combat phase of the same side: up to [moves] counters of
     * the side, in id order, move into an enemy zone of control without bringing a nation into the war, so
     * there are combats to declare and obligations to fulfil.
     */
    fun atCombat(
        ruleset: String,
        seed: Long = SampleCampaign.SEED,
        moves: Int = 6,
        language: String = "",
    ): PlayLog {
        val (context, start) = atMovement(ruleset, seed, language)
        var log = PlayLog.of(context, start)
        var moved = 0
        val own =
            start.counters.keys
                .filter { start.sideOfOrNull(context.counter(it)!!.nation) == start.activeSide }
                .sortedBy { it.value }
        for (id in own) {
            if (moved == moves) break
            val options = MoveOptions.of(context, log.state, id) ?: continue
            for (target in options.targets.values.filter { it.kind == TargetKind.MOVE && it.stopsInEnemyZone }) {
                val result = log.preview(target.action) as? ActionResult.Applied ?: continue
                if (result.events.any { it is DiplomacyEvent.NationEnteredWar }) continue
                log = (log.apply(target.action) as PlayLog.Step.Applied).log
                moved++
                break
            }
        }
        val step = log.apply(GameAction.EndPhase(log.state.activeSide)) as PlayLog.Step.Applied
        check(step.log.state.phase == StandardRuleset.COMBAT) { "Not at the combat phase" }
        return step.log
    }
}

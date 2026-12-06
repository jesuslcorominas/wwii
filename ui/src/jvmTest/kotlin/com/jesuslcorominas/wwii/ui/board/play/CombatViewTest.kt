package com.jesuslcorominas.wwii.ui.board.play

import com.jesuslcorominas.wwii.core.combat.BattleKind
import com.jesuslcorominas.wwii.core.combat.Combat
import com.jesuslcorominas.wwii.core.combat.CombatEvent
import com.jesuslcorominas.wwii.core.combat.CombatPreview
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.RngState
import com.jesuslcorominas.wwii.ui.settings.AnimationLevel
import java.io.File
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the combat panel and the board show, against the engine, on real games of Europe 1939. */
class CombatViewTest {
    private val presets = listOf(RealGames.CLASSIC, RealGames.ADVANCED)

    private fun declarations(log: PlayLog): List<CombatSelection.Declaring> {
        val interaction = CombatInteraction(setOf(log.state.activeSide))
        return CombatOptions.targets(log.context, log.state).map {
            interaction.tap(log, CombatSelection.None, it, true).selection as CombatSelection.Declaring
        }
    }

    @Test
    fun theProbabilityShownIsTheEngines() {
        for (preset in presets) {
            val log = RealGames.atCombat(preset)
            // The combats the real game offers (surface on turn 1), plus a combined attack and an air combat.
            val cases =
                declarations(log).map { log to it } +
                    listOf(RealCombats.combined(preset), RealCombats.air(preset)).map { setup ->
                        setup.log to
                            CombatSelection.Declaring(
                                setup.action.side,
                                setup.action.targets,
                                setup.action.attackers,
                                Combat.preview(setup.log.context, setup.log.state, setup.action),
                            )
                    }
            val kinds = mutableSetOf<BattleKind>()
            for ((on, selection) in cases) {
                val engine = Combat.preview(on.context, on.state, selection.action)
                val stage =
                    assertIs<CombatPanelModel.Stage.Declaring>(
                        CombatView.of(on.context, on.state, selection).panel.stage,
                    )
                when (engine) {
                    is CombatPreview.Legal -> {
                        val odds = stage.odds!!
                        assertEquals(engine.odds.attackerWins, odds.win)
                        assertEquals(engine.odds.noEffect, odds.noEffect)
                        assertEquals(engine.odds.defenderWins, odds.lose)
                        assertEquals(engine.odds.expectedAttackerLosses, odds.expectedAttackerLosses)
                        assertEquals(engine.odds.expectedDefenderLosses, odds.expectedDefenderLosses)
                        assertEquals((engine.odds.attackerWins * 100).roundToInt(), wholePercent(odds.win))
                        assertEquals(engine.battle.attackers, stage.attackers)
                        assertEquals(engine.battle.defenders, stage.defenders)
                        assertEquals(engine.battle.kind, stage.kind)
                        assertNull(stage.rejection)
                        kinds += engine.battle.kind
                    }
                    is CombatPreview.Illegal -> {
                        assertNull(stage.odds)
                        assertEquals(engine.reason, stage.rejection)
                    }
                }
            }
            // Fails if the real game stops giving any kind of combat.
            assertEquals(BattleKind.entries.toSet(), kinds, preset)
        }
    }

    @Test
    fun numbersAreWrittenAsEachLanguageWritesThem() {
        val dir = File(System.getProperty("wwii.uiResourcesDir") ?: error("wwii.uiResourcesDir is not set"))

        fun text(
            folder: String,
            name: String,
        ): String =
            Regex("<string name=\"$name\">(.*?)</string>")
                .find(dir.resolve("$folder/strings.xml").readText())!!
                .groupValues[1]

        assertEquals("%1\$d\u00A0%", text("values", "combat_percent"))
        assertEquals("%1\$d,%2\$d", text("values", "combat_decimal"))
        assertEquals("%1\$d%", text("values-en", "combat_percent"))
        assertEquals("%1\$d.%2\$d", text("values-en", "combat_decimal"))
    }

    @Test
    fun theBoardShowsTargetsAttackersAndObligations() {
        val log = RealGames.atCombat(RealGames.CLASSIC)
        val idle = CombatView.of(log.context, log.state, CombatSelection.None)
        assertEquals(CombatOptions.targets(log.context, log.state), idle.highlights.reach)
        assertEquals(
            Combat
                .openObligations(log.context, log.state)
                .values
                .flatten()
                .toSet(),
            idle.highlights.zoneOfControl,
        )
        assertEquals(Combat.openObligations(log.context, log.state).size, idle.panel.obligations)

        val selection = declarations(log).first { it.legal != null }
        val view = CombatView.of(log.context, log.state, selection)
        assertEquals(selection.targets.toSet(), view.highlights.attacked.keys)
        assertEquals(selection.attackers.map { log.state.hexOf(it) }.toSet(), view.highlights.selected)
        assertTrue(selection.targets.none { it in view.highlights.reach })
    }

    @Test
    fun theResultComesFromTheEventsOfTheEngine() {
        val base = RealGames.atCombat(RealGames.ADVANCED)
        var retreats = false
        for (seed in 1L..40L) {
            val log = PlayLog.of(base.context, base.state.copy(rng = RngState.seeded(seed)))
            for (selection in declarations(log)) {
                val legal = selection.legal ?: continue
                val step = log.apply(selection.action) as PlayLog.Step.Applied
                val rolling = CombatInteraction(setOf(log.state.activeSide)).rolled(legal.battle, step.events)
                val stage =
                    assertIs<CombatPanelModel.Stage.Rolling>(
                        CombatView.of(step.log.context, step.log.state, rolling).panel.stage,
                    )
                assertEquals(log.context.ruleset.config.combat.system.faces, stage.faces)
                val first =
                    step.events
                        .filterIsInstance<CombatEvent.CombatResolved>()
                        .single()
                        .rounds
                        .first()
                assertEquals(first.attackerFaces + first.defenderFaces, stage.finalFaces)
                val outcome = stage.outcome
                val resolved = step.events.filterIsInstance<CombatEvent.CombatResolved>().single()
                assertEquals(resolved.rounds, outcome.rounds)
                assertEquals(resolved.winner, outcome.winner)
                assertEquals(resolved.casualtyRolls, outcome.casualtyRolls)
                val eliminated = step.events.filterIsInstance<CombatEvent.CounterEliminated>().map { it.counter }
                assertEquals(eliminated.toSet(), (outcome.attackersEliminated + outcome.defendersEliminated).toSet())
                for (id in outcome.attackersEliminated + outcome.defendersEliminated) {
                    assertEquals(CounterLocation.Eliminated, step.log.state.locationOf(id))
                }
                val retreated =
                    step.events
                        .filterIsInstance<CombatEvent.CounterRetreated>()
                        .map { it.counter }
                        .toSet()
                assertEquals(retreated, (outcome.attackersRetreated + outcome.defendersRetreated).toSet())
                retreats = retreats || retreated.isNotEmpty()
            }
            if (retreats) return
        }
        assertTrue(retreats, "no retreat in 40 seeds")
    }

    @Test
    fun theDiceRollForTheChosenAnimationAndShowTheSystemsFaces() {
        assertEquals(600, DiceRoll.durationMillis(AnimationLevel.FULL))
        assertEquals(300, DiceRoll.durationMillis(AnimationLevel.FAST))
        assertEquals(0, DiceRoll.durationMillis(AnimationLevel.NONE))
        val faces =
            RealGames
                .context(RealGames.ADVANCED)
                .ruleset.config.combat.system.faces
        for (step in 0..19) {
            for (seat in 0..3) assertTrue(DiceRoll.faceAt(faces, step / 20f, seat, final = faces.last()) in faces)
        }
        // At the end of the roll every die shows the face the engine threw.
        assertEquals(faces.first(), DiceRoll.faceAt(faces, 1f, seat = 2, final = faces.first()))
    }
}

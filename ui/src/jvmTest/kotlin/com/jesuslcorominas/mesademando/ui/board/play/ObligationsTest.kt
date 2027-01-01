package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatRejection
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.click
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseButton
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseRefusal
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.settle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The zone of control obligations still open, as the player sees them (#202): the list of the panel, the map
 * and what the «next phase» button says when the engine does not let the phase close, on real games.
 */
class ObligationsTest {
    private val presets = listOf(RealGames.CLASSIC, RealGames.ADVANCED)

    private fun interactionFor(log: PlayLog) = CombatInteraction(setOf(log.state.activeSide))

    @Test
    fun theListIsTheEnginesOpenObligationsWithTheHexOfEachCounter() {
        for (preset in presets) {
            val log = RealGames.atCombat(preset)
            val open = Combat.openObligations(log.context, log.state)
            val list = Obligation.of(log.context, log.state)
            assertTrue(list.isNotEmpty(), preset)
            assertEquals(open.keys.toList(), list.map { it.counter }, preset)
            assertEquals(open.values.toList(), list.map { it.targets }, preset)
            for (obligation in list) {
                assertEquals(CounterLocation.OnMap(obligation.hex), log.state.locationOf(obligation.counter), preset)
            }
            assertEquals(list, CombatView.of(log.context, log.state, CombatSelection.None).panel.obligations, preset)
        }
    }

    @Test
    fun onTheBoardTheOpenTargetsAreDashedAndApartFromTheOtherTargets() {
        for (preset in presets) {
            val log = RealGames.atCombat(preset)
            val owed = Obligation.of(log.context, log.state).flatMap { it.targets }.toSet()
            val idle = CombatView.of(log.context, log.state, CombatSelection.None).highlights
            assertEquals(owed, idle.zoneOfControl, preset)
            assertEquals(CombatOptions.targets(log.context, log.state) - owed, idle.reach, preset)
            assertTrue(idle.reach.none { it in idle.zoneOfControl }, preset)
        }
    }

    @Test
    fun goingToAnObligationCentresItsCounterAndMarksItsTargets() {
        for (preset in presets) {
            val log = RealGames.atCombat(preset)
            for (obligation in Obligation.of(log.context, log.state)) {
                val outcome = interactionFor(log).goToObligation(log, obligation)
                assertEquals(CombatEffect.ZoomTo(obligation.hex), outcome.effect, preset)
                val declaring = assertIs<CombatSelection.Declaring>(outcome.selection, preset)
                assertTrue(obligation.counter in declaring.attackers, preset)
                val target = declaring.targets.single()
                assertTrue(target in obligation.targets, preset)
                assertTrue(Combat.canAttackAlone(log.context, log.state, obligation.counter, target), preset)

                val highlights = CombatView.of(log.context, log.state, declaring).highlights
                assertEquals(setOf(target), highlights.attacked.keys, preset)
                assertTrue(obligation.hex in highlights.selected, preset)
                // Its other open targets stay dashed, not mixed with the rest.
                assertTrue((obligation.targets - target).all { it in highlights.zoneOfControl }, preset)
                assertTrue(highlights.reach.none { it in highlights.zoneOfControl }, preset)
            }
        }
    }

    @Test
    fun theListShrinksAsObligationsAreMetAndEndsEmpty() {
        val start = RealGames.atCombat(RealGames.CLASSIC)
        var log = start
        var left = Obligation.of(log.context, log.state)
        var guard = left.size
        while (left.isNotEmpty() && guard-- >= 0) {
            val declaring =
                assertIs<CombatSelection.Declaring>(interactionFor(log).goToObligation(log, left.first()).selection)
            assertNotNull(declaring.legal)
            log = assertIs<PlayLog.Step.Applied>(log.apply(declaring.action)).log
            // An advance after combat left open does not keep the list from updating.
            val now = Obligation.of(log.context, log.state)
            assertTrue(now.size < left.size, "each combat meets at least its own obligation")
            assertTrue(now.none { it.counter == left.first().counter })
            assertEquals(now, CombatView.of(log.context, log.state, CombatSelection.None).panel.obligations)
            left = now
        }
        assertTrue(left.isEmpty())
        assertTrue(
            CombatView
                .of(log.context, log.state, CombatSelection.None)
                .highlights.zoneOfControl
                .isEmpty(),
        )
    }

    @Test
    fun theButtonIsToldTheObligationsTheEngineRefusedWith() {
        for (preset in presets) {
            val log = RealGames.atCombat(preset)
            val refused = assertIs<PhaseAdvance.Outcome.Refused>(PhaseAdvance.advance(log), preset)
            val reason = assertIs<CombatRejection.UnfulfilledObligation>(refused.reason, preset)
            val told = assertIs<PhaseRefusal.Obligations>(PhaseAdvance.refusalOf(log, reason), preset)
            assertEquals(reason.counter, told.open.first().counter, preset)
            assertEquals(Obligation.of(log.context, log.state).toSet(), told.open.toSet(), preset)

            // Named by the engine, another obligation leads.
            val second = told.open.last()
            val other =
                PhaseAdvance.refusalOf(
                    log,
                    CombatRejection.UnfulfilledObligation(second.counter, second.targets),
                )
            assertEquals(second, assertIs<PhaseRefusal.Obligations>(other).open.first(), preset)

            val anyOther = CombatRejection.NotAnAdvanceHex(second.hex)
            assertEquals(PhaseRefusal.Other, PhaseAdvance.refusalOf(log, anyOther), preset)
        }
    }

    @Test
    fun theRefusalSaysWhichCounterAndWhereInBothLanguagesAndLeadsToIt() {
        val log = RealGames.atCombat(RealGames.CLASSIC)
        val open = Obligation.of(log.context, log.state)
        val refusal = PhaseRefusal.Obligations(log.context, open)
        val first = open.first()
        val nation =
            log.context.catalog
                .nation(log.context.counter(first.counter)!!.nation)!!
                .name
        val next = PhaseAdvance.nextStop(log.context, log.state)
        val expected =
            mapOf(
                AppLanguage.SPANISH to listOf("Todavía no se puede pasar de fase", "tiene que atacar"),
                AppLanguage.ENGLISH to listOf("The phase cannot end yet", "has to attack"),
            )
        for ((language, words) in expected) {
            for (scale in listOf(AppSettings.DEFAULT_TEXT_SCALE, AppSettings.TEXT_SCALE_RANGE.last)) {
                var went: Obligation? = null
                composed(language, SMALL_PHONE_DP, 640, scale, content = {
                    Column(Modifier.fillMaxWidth()) {
                        PhaseButton(next, 0, false, true, refusal, {}, {}, onObligation = { went = it })
                    }
                }) { scene ->
                    val labels = scene.labels()
                    assertTrue(labels.any { it.startsWith(words[0]) }, "$language $scale: $labels")
                    val line = scene.nodes().first { node -> node.labels.any { words[1] in it && nation in it } }
                    // A button for screen readers, that says where it goes.
                    assertNotNull(line.config.getOrNull(SemanticsActions.OnClick)?.label, "$language $scale")
                    line.click()
                    assertEquals(first, went, "$language $scale")
                    // Told as it shows, and whole: no line cut on a small phone with the largest text.
                    assertTrue(
                        scene.nodes(merged = false).any { it.config.getOrNull(SemanticsProperties.LiveRegion) != null },
                        "$language $scale",
                    )
                    assertEquals(emptyList(), scene.cutTexts(), "$language $scale")
                }
            }
        }
    }

    @Test
    fun eachLineOfThePanelListSaysItsObligationAndGoesToIt() {
        val log = RealGames.atCombat(RealGames.CLASSIC)
        val model = CombatView.of(log.context, log.state, CombatSelection.None).panel
        assertTrue(model.obligations.size > 1, "the real game leaves several obligations")
        for (scale in listOf(AppSettings.DEFAULT_TEXT_SCALE, AppSettings.TEXT_SCALE_RANGE.last)) {
            val went = mutableListOf<Obligation>()
            composed(AppLanguage.SPANISH, SMALL_PHONE_DP, 1400, scale, content = {
                CombatPrompt(log.context, RealData.board.style, model) { went += it }
            }) { scene ->
                val lines = scene.nodes().filter { node -> node.labels.any { "tiene que atacar" in it } }
                assertEquals(model.obligations.size, lines.size, "$scale")
                for (line in lines) {
                    assertNotNull(line.config.getOrNull(SemanticsActions.OnClick)?.label)
                    assertTrue(line.labels.none { it.startsWith("→") }, "the arrow is not read: ${line.labels}")
                    line.click()
                }
                assertEquals(model.obligations, went, "$scale")
                scene.settle()
            }
        }
    }

    private companion object {
        /** A small phone in portrait. */
        const val SMALL_PHONE_DP = 320
    }
}

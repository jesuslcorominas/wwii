package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.game.hud.HudBar
import com.jesuslcorominas.mesademando.ui.game.hud.HudModel
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseButton
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_hint_declaring
import com.jesuslcorominas.mesademando.ui.rulebook.LocalOpenRule
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The declaration of a combat shows its odds, expected losses and counters with no scroll in a phone of 390 × 844 dp
 * in portrait, with the safe area of a phone with a notch: the layout of [PlayableBoard] (the compact HUD
 * bar, the map, and the panel of [PORTRAIT_PANEL_SHARE] with the phase button at its foot), with the
 * largest declaration of each preset. Only the line of help, the last block, may be left under the fold.
 */
class CombatPanelFitTest {
    private val style = RealData.board.style

    private fun largestDeclaration(log: PlayLog): CombatSelection.Declaring {
        val interaction = CombatInteraction(setOf(log.state.activeSide))
        return CombatOptions
            .targets(log.context, log.state)
            .map { interaction.tap(log, CombatSelection.None, it, true).selection as CombatSelection.Declaring }
            .mapNotNull { selection -> selection.legal?.let { selection to it.battle.defenders.size } }
            .maxBy { (selection, defenders) -> selection.attackers.size + defenders }
            .first
    }

    private class Heights(
        var given: Int = 0,
        var panel: Int = 0,
        var hint: Int = 0,
    )

    private fun heights(log: PlayLog): Heights {
        val selection = largestDeclaration(log)
        val view = CombatView.of(log.context, log.state, selection)
        val sides: List<Side> =
            log.state.counters.keys
                .mapNotNull { log.state.sideOfOrNull(log.context.counter(it)!!.nation) }
                .distinct()
        val hud = HudModel.of(log.context, log.state, sides, setOf(log.state.activeSide))
        val next = PhaseAdvance.nextStop(log.context, log.state)
        val heights = Heights()
        onScene(WIDTH_DP * DENSITY, HEIGHT_DP * DENSITY, Density(DENSITY.toFloat()), content = {
            // As in a game, which offers the rulebook: «See rule» takes its place in the panel.
            CompositionLocalProvider(LocalOpenRule provides {}) {
                AppTheme {
                    BoxWithConstraints(
                        Modifier.fillMaxSize().padding(top = SAFE_TOP_DP.dp, bottom = SAFE_BOTTOM_DP.dp),
                    ) {
                        val panelMaxHeight = maxHeight * PORTRAIT_PANEL_SHARE
                        Column(Modifier.fillMaxSize()) {
                            HudBar(hud, compact = true, onCounters = {})
                            Box(Modifier.weight(1f).fillMaxWidth())
                            Column(Modifier.fillMaxWidth().heightIn(max = panelMaxHeight)) {
                                Box(
                                    Modifier
                                        .weight(1f, fill = false)
                                        .fillMaxWidth()
                                        .onGloballyPositioned { heights.given = it.size.height },
                                ) {
                                    CombatPanel(
                                        log.context,
                                        style,
                                        view.panel,
                                        AnimationLevel.NONE,
                                        {},
                                        {},
                                        {},
                                        {},
                                        {},
                                        Modifier
                                            .fillMaxWidth()
                                            // A finite maximum over the screen: the panel takes its natural height.
                                            .requiredHeightIn(max = HEIGHT_DP.dp)
                                            .onGloballyPositioned { heights.panel = it.size.height },
                                    )
                                }
                                PhaseButton(next, 0, false, true, null, {}, {})
                            }
                        }
                    }
                    // The line of help alone, at the width of the panel's content, measured with no limit.
                    Box(Modifier.size(0.dp).wrapContentSize(Alignment.TopStart, unbounded = true)) {
                        Box(
                            Modifier
                                .width((WIDTH_DP - 2 * PANEL_PADDING_DP).dp)
                                .onGloballyPositioned { heights.hint = it.size.height },
                        ) {
                            CombatHint(Res.string.combat_hint_declaring, Color.White)
                        }
                    }
                }
            }
        }) { scene -> repeat(3) { scene.render(it * 100_000_000L) } }
        return heights
    }

    @Test
    fun theWholeDeclarationFitsAPhoneInPortraitWithBothPresets() {
        for (ruleset in listOf(RealGames.CLASSIC, RealGames.ADVANCED)) {
            val heights = heights(RealGames.atCombat(ruleset))
            assertTrue(heights.hint > 0 && heights.panel > heights.hint, "$ruleset: nothing measured")
            val upToHint = heights.panel - heights.hint - COMBAT_GAP * DENSITY
            assertTrue(
                upToHint <= heights.given,
                "$ruleset: all but the line of help needs $upToHint px and the panel gives ${heights.given}",
            )
        }
    }

    /**
     * The verdict of a combat played shows whole on the narrowest phone, short or not, with the default and the
     * largest text, whatever dice each side threw: the panel of [PORTRAIT_PANEL_SHARE] with the phase button at its
     * foot, under the bars of the system.
     */
    @Test
    fun theVerdictOfACombatPlayedShowsWholeOnANarrowPhone() {
        val wrong = mutableListOf<String>()
        for (ruleset in listOf(RealGames.CLASSIC, RealGames.ADVANCED)) {
            val log = RealGames.atCombat(ruleset)
            val faces = log.context.ruleset.config.combat.system.faces
            val next = PhaseAdvance.nextStop(log.context, log.state)
            for ((attackers, defenders) in listOf(1 to 1, 2 to 1, 3 to 2)) {
                val round =
                    CombatRound(
                        List(attackers) { 5 },
                        List(defenders) { 4 },
                        List(attackers) { faces[it % faces.size] },
                        List(defenders) { faces[(it + 1) % faces.size] },
                    )
                val outcome =
                    CombatPanelModel.Outcome(
                        BattleKind.SURFACE,
                        emptyList(),
                        emptyList(),
                        listOf(round),
                        CombatWinner.ATTACKER,
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        emptyList(),
                    )
                val model = CombatPanelModel(emptyList(), CombatPanelModel.Stage.Played(outcome))
                for (heightDp in listOf(640, 740)) {
                    for (scale in listOf(AppSettings.DEFAULT_TEXT_SCALE, AppSettings.TEXT_SCALE_RANGE.last)) {
                        composed(AppLanguage.SPANISH, NARROW_DP, heightDp, scale, content = {
                            BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = SYSTEM_BARS_DP.dp)) {
                                val panelMaxHeight = maxHeight * PORTRAIT_PANEL_SHARE
                                Column(Modifier.fillMaxSize()) {
                                    Box(Modifier.weight(1f).fillMaxWidth())
                                    Column(Modifier.fillMaxWidth().heightIn(max = panelMaxHeight)) {
                                        Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                                            CombatPanel(
                                                log.context,
                                                style,
                                                model,
                                                AnimationLevel.NONE,
                                                {},
                                                {},
                                                {},
                                                {},
                                                {},
                                                Modifier.fillMaxWidth(),
                                            )
                                        }
                                        PhaseButton(next, 0, false, true, null, {}, {})
                                    }
                                }
                            }
                        }) { scene ->
                            // Time for the panel to scroll to the verdict.
                            repeat(10) { scene.render((it + 10) * 100_000_000L).close() }
                            val verdict = scene.nodes().first { node -> node.labels.any { it == "VICTORIA" } }
                            val whole = verdict.layoutBounds.height
                            val shown = verdict.boundsInRoot.height
                            if (shown < whole - 1f) {
                                wrong +=
                                    "$ruleset ${attackers}v$defenders, $NARROW_DP×$heightDp, $scale %: $shown of $whole px"
                            }
                        }
                    }
                }
            }
        }
        assertEquals(emptyList(), wrong)
    }

    private companion object {
        const val NARROW_DP = 360

        /** The bars of the system above and below the app, on a phone with no notch. */
        const val SYSTEM_BARS_DP = 24

        const val WIDTH_DP = 390
        const val HEIGHT_DP = 844
        const val DENSITY = 3

        /** The safe area of a phone of 390 × 844 dp with a notch. */
        const val SAFE_TOP_DP = 47
        const val SAFE_BOTTOM_DP = 34

        /** Horizontal padding of [CombatPanel]. */
        const val PANEL_PADDING_DP = 16
    }
}

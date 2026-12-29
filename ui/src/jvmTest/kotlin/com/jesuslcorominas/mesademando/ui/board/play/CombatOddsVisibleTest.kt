package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.Fighter
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.cutTexts
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseButton
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.layoutBounds
import com.jesuslcorominas.mesademando.ui.nodes
import com.jesuslcorominas.mesademando.ui.rulebook.LocalOpenRule
import com.jesuslcorominas.mesademando.ui.save
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.AppSettings
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The chance of victory of a combat being declared shows whole with no scroll in a phone of 360 dp of width, whoever
 * fights: the panel below the map, as [PlayableBoard] lays it out, with the phase button at its foot. The images are
 * kept in `build/reports/combat/`.
 */
class CombatOddsVisibleTest {
    private class Case(
        val name: String,
        val log: PlayLog,
        val panel: CombatPanelModel,
    )

    private val chance =
        mapOf(AppLanguage.SPANISH to "Probabilidad de victoria", AppLanguage.ENGLISH to "Chance of victory")

    private fun combined(ruleset: String): Case {
        val setup = RealCombats.combined(ruleset)
        val interaction = CombatInteraction(setOf(setup.log.state.activeSide))
        val declaring =
            listOf(setup.surface!!, setup.air!!)
                .map { setup.log.state.hexOf(it)!! }
                .fold(
                    interaction.tap(setup.log, CombatSelection.None, setup.target, true).selection,
                ) { selection, hex ->
                    val chosen = (selection as? CombatSelection.Declaring)?.attackers.orEmpty()
                    if (chosen.any { setup.log.state.hexOf(it) == hex }) {
                        selection
                    } else {
                        interaction.tap(setup.log, selection, hex, true).selection
                    }
                }
        return Case("combined-$ruleset", setup.log, CombatView.of(setup.log.context, setup.log.state, declaring).panel)
    }

    /** The combined attack of [case] as if [attackers] and [defenders] counters of the nations given fought in it. */
    private fun Case.foughtBy(
        name: String,
        attackers: Pair<String, Int>,
        defenders: Pair<String, Int>,
    ): Case {
        val stage = panel.stage as CombatPanelModel.Stage.Declaring

        fun side(
            of: List<Fighter>,
            nation: String,
            count: Int,
        ): List<Fighter> {
            val counters =
                log.context.catalog.counters
                    .filter { it.nation == NationId(nation) }
            val air = counters.first { it.type == CounterType.AIR }
            val land = counters.filter { it.type == CounterType.LAND }
            return (land.take(count - 1) + air).mapIndexed { i, counter -> of[i % of.size].copy(id = counter.id) }
        }
        return Case(
            name,
            log,
            panel.copy(
                stage =
                    stage.copy(
                        attackers = side(stage.attackers, attackers.first, attackers.second),
                        defenders = side(stage.defenders, defenders.first, defenders.second),
                    ),
            ),
        )
    }

    private val cases by lazy {
        listOf(RealGames.CLASSIC, RealGames.ADVANCED).flatMap { ruleset ->
            val combined = combined(ruleset)
            listOf(
                combined,
                combined.foughtBy("soviet-pair-$ruleset", "SUN" to 2, "DEU" to 1),
                combined.foughtBy("crowded-$ruleset", "SUN" to 6, "GBR" to 6),
            )
        }
    }

    @Composable
    private fun Phone(case: Case) {
        CompositionLocalProvider(LocalOpenRule provides {}) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(top = SAFE_TOP_DP.dp, bottom = SAFE_BOTTOM_DP.dp)) {
                val panelMaxHeight = maxHeight * PORTRAIT_PANEL_SHARE
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth())
                    Column(Modifier.fillMaxWidth().heightIn(max = panelMaxHeight)) {
                        CombatPanel(
                            case.log.context,
                            RealData.board.style,
                            case.panel,
                            AnimationLevel.NONE,
                            {},
                            {},
                            {},
                            {},
                            {},
                            Modifier.weight(1f, fill = false).fillMaxWidth(),
                        )
                        // As the footer of the panel in PlayableBoard.
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            PhaseButton(
                                PhaseAdvance.nextStop(case.log.context, case.log.state),
                                0,
                                false,
                                true,
                                false,
                                {},
                                {},
                            )
                        }
                    }
                }
            }
        }
    }

    /** What the scroll of the panel leaves out of the node, in pixels. */
    private fun SemanticsNode.hidden(): Float = size.height - boundsInRoot.height

    @Test
    fun theChanceOfVictoryShowsWithNoScrollWhoeverFights() {
        val hidden =
            cases.flatMap { case ->
                chance.flatMap { (language, label) ->
                    listOf(100, 130).mapNotNull { scale ->
                        composed(language, WIDTH_DP, HEIGHT_DP, scale, { Phone(case) }) { scene ->
                            val look = "${case.name}-${language.code}-$scale"
                            scene.save(File("build/reports/combat/odds-$look.png"))
                            val texts = scene.nodes(merged = false)
                            val row = assertNotNull(texts.firstOrNull { label in it.labels }, look)
                            val figure = texts[texts.indexOf(row) + 1]
                            val out = maxOf(row.hidden(), figure.hidden())
                            // Read in the order it is seen, with the buttons always on screen.
                            val counters =
                                texts.first { node ->
                                    node.labels.any { it.startsWith(LAND.getValue(language)) }
                                }
                            assertTrue(texts.indexOf(row) < texts.indexOf(counters), look)
                            assertTrue(figure.layoutBounds.bottom <= counters.layoutBounds.top, look)
                            for (button in BUTTONS.getValue(language)) {
                                assertEquals(
                                    0f,
                                    assertNotNull(texts.firstOrNull { button in it.labels }, look).hidden(),
                                )
                            }
                            "$look: $out px hidden of ${row.labels + figure.labels}".takeIf { out > 1f }
                        }
                    }
                }
            }

        assertEquals(emptyList(), hidden)
    }

    /** The narrowest panel is the one beside the board: the texts of its buttons show whole at any text size. */
    @Test
    fun theButtonsAreNotCutBesideTheBoard() {
        val counter =
            (cases.first().panel.stage as CombatPanelModel.Stage.Declaring).attackers.first()
        val stages =
            listOf(
                cases.first().panel.stage,
                CombatPanelModel.Stage.Advancing(counter.id, counter.hex, others = 0),
            )
        val cut =
            stages.flatMap { stage ->
                chance.keys.flatMap { language ->
                    (AppSettings.TEXT_SCALE_RANGE step AppSettings.TEXT_SCALE_STEP).flatMap { scale ->
                        composed(language, SIDE_PANEL_DP, HEIGHT_DP, scale, { Panel(cases.first(), stage) }) { scene ->
                            scene.cutTexts().map { "${language.code} $scale %: $it" }
                        }
                    }
                }
            }

        assertEquals(emptyList(), cut)
    }

    @Composable
    private fun Panel(
        case: Case,
        stage: CombatPanelModel.Stage,
    ) = CombatPanel(
        case.log.context,
        RealData.board.style,
        case.panel.copy(stage = stage),
        AnimationLevel.NONE,
        {},
        {},
        {},
        {},
        {},
    )

    private companion object {
        /** Width of the panel beside the board in PlayableBoard. */
        const val SIDE_PANEL_DP = 300

        const val WIDTH_DP = 360
        const val HEIGHT_DP = 800

        /** The status bar and the navigation bar with buttons of an Android phone. */
        const val SAFE_TOP_DP = 24
        const val SAFE_BOTTOM_DP = 48

        val LAND = mapOf(AppLanguage.SPANISH to "Terrestre", AppLanguage.ENGLISH to "Land")
        val BUTTONS =
            mapOf(
                AppLanguage.SPANISH to listOf("Cancelar", "Tirar dados"),
                AppLanguage.ENGLISH to listOf("Cancel", "Roll the dice"),
            )
    }
}

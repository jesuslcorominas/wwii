package com.jesuslcorominas.mesademando.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.DrawReason
import com.jesuslcorominas.mesademando.core.game.GameResult
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.victory.Victory
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.CombatPanel
import com.jesuslcorominas.mesademando.ui.board.play.CombatPanelModel
import com.jesuslcorominas.mesademando.ui.board.play.RealGames
import com.jesuslcorominas.mesademando.ui.game.hud.ObjectivesPanel
import com.jesuslcorominas.mesademando.ui.game.hud.ObjectivesSummary
import com.jesuslcorominas.mesademando.ui.gameover.GameOverScreen
import com.jesuslcorominas.mesademando.ui.gameover.GameOverSummary
import com.jesuslcorominas.mesademando.ui.navigation.WindowWidthClassProvider
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.NewGameScreen
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Draws every text of victory where it is read, in both languages and at the width of a phone and of a wide
 * window, and with the largest text. The images are kept in `build/reports/victory-texts/` to look at.
 */
class VictoryTextsRenderTest {
    private val library = GameLibrary.of(TestData.documents())
    private val endings = TestData.endings(library)
    private val outputDir = File("build/reports/victory-texts")

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private class Look(
        val name: String,
        val widthDp: Int,
        val heightDp: Int,
        val language: AppLanguage,
        val textScalePercent: Int = 100,
    )

    /** Taller than a real phone, so that the whole of what scrolls is seen. */
    private val looks =
        listOf(
            Look("phone-es", 375, 1700, AppLanguage.SPANISH),
            Look("phone-en", 375, 1700, AppLanguage.ENGLISH),
            Look("wide-es", 1280, 800, AppLanguage.SPANISH),
            Look("wide-en", 1280, 800, AppLanguage.ENGLISH),
            Look("phone-es-130", 375, 2100, AppLanguage.SPANISH, textScalePercent = 130),
        )

    private fun draw(
        name: String,
        look: Look,
        prepare: (ImageComposeScene) -> Unit = {},
        content: @Composable () -> Unit,
    ) = composed(look.language, look.widthDp, look.heightDp, look.textScalePercent, content = {
        WindowWidthClassProvider(content)
    }) { scene ->
        prepare(scene)
        scene.settle()
        scene.save(outputDir.resolve("$name-${look.name}.png"))
        assertTrue(scene.labels().isNotEmpty(), "$name draws nothing")
    }

    /** Presses the button of [label], which in a wide window is also a title of the summary. */
    private fun ImageComposeScene.press(label: String) =
        nodes()
            .first { label in it.labels && it.config.getOrNull(SemanticsActions.OnClick) != null }
            .click()

    @Test
    fun newGameWithEverySetupAndPreset() {
        for (setup in library.setups) {
            for (preset in setup.presets) {
                for (look in looks) {
                    draw(
                        "new-game-${setup.setup.id}-${preset.id}",
                        look,
                        prepare = { it.press(preset.name) },
                    ) { NewGameScreen(GameLibrary(listOf(setup)), onBack = {}, onStart = {}) }
                }
            }
        }
    }

    @Test
    fun theObjectivesPanelWithHowToWinOpen() {
        for (preset in library.setups.first().presets) {
            val session = NewGameModel.initial(library).selectPreset(preset.id).start(seed = 3)
            val state = AutoDeployment.start(session.context, seed = 3)
            val summary = ObjectivesSummary.of(session.context, state, session.sides)
            for (look in looks) {
                val title = if (look.language == AppLanguage.SPANISH) "Cómo se gana" else "How to win"
                val cities = if (look.language == AppLanguage.SPANISH) "Ver ciudades" else "Show cities"
                draw(
                    "objectives-${preset.id}",
                    look,
                    prepare = {
                        it.node(title)!!.click()
                        it.settle()
                        it.node(cities)!!.click()
                    },
                ) {
                    // The panel has the width of the phone below the board, and a fixed one beside it.
                    val width = if (look.widthDp > PANEL_WIDTH_DP * 2) PANEL_WIDTH_DP else look.widthDp
                    Column(
                        Modifier.width(width.dp).background(AppColors.surfaceContainer).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { ObjectivesPanel(summary, session.context, onCity = {}, onClose = {}) }
                }
            }
        }
    }

    @Test
    fun theThreeResultsOfAnAttack() {
        val log = RealGames.atCombat(RealGames.ADVANCED)
        val (own, enemy) =
            log.state.counters.keys.partition {
                log.state.sideOfOrNull(log.context.counter(it)!!.nation) == log.state.activeSide
            }
        val base =
            CombatPanelModel.Outcome(
                kind = BattleKind.SURFACE,
                attackers = emptyList(),
                defenders = emptyList(),
                rounds = emptyList(),
                winner = null,
                casualtyRolls = emptyList(),
                attackersEliminated = emptyList(),
                defendersEliminated = emptyList(),
                attackersRetreated = emptyList(),
                defendersRetreated = emptyList(),
            )
        val results =
            mapOf(
                "won" to
                    base.copy(
                        winner = CombatWinner.ATTACKER,
                        casualtyRolls = listOf(8, 3),
                        defendersEliminated = enemy.take(1),
                        defendersRetreated = enemy.drop(1).take(2),
                        standChecks =
                            listOf(
                                CombatPanelModel.StandCheck(enemy[3], 2, true, null),
                                CombatPanelModel.StandCheck(
                                    enemy[4],
                                    9,
                                    false,
                                    CombatPanelModel.StandCheck.Fate.RETREATED,
                                ),
                                CombatPanelModel.StandCheck(
                                    enemy[5],
                                    7,
                                    false,
                                    CombatPanelModel.StandCheck.Fate.ELIMINATED,
                                ),
                            ),
                    ),
                "lost" to
                    base.copy(
                        winner = CombatWinner.DEFENDER,
                        attackersEliminated = own.take(1),
                        attackersRetreated = own.drop(1).take(1),
                    ),
                "no-effect" to base,
            )
        for ((name, outcome) in results) {
            for (look in looks) {
                draw("combat-$name", look) {
                    val width = if (look.widthDp > PANEL_WIDTH_DP * 2) PANEL_WIDTH_DP else look.widthDp
                    CombatPanel(
                        log.context,
                        RealData.board.style,
                        CombatPanelModel(emptyList(), CombatPanelModel.Stage.Played(outcome)),
                        AnimationLevel.NONE,
                        {},
                        {},
                        {},
                        {},
                        {},
                        Modifier.width(width.dp),
                    )
                }
            }
        }
    }

    /**
     * The campaign with [preset] closing its last turn, with [counters] in play of each side (the rest are out
     * of the game) and one of every [step] objective cities held by a nation of [owner], or as it started without one.
     */
    private fun ended(
        preset: RulesPreset,
        counters: Map<Side, Int>,
        owner: Side? = null,
        step: Int = 1,
    ): Pair<GameSession, GameState> {
        val session = NewGameModel.initial(library).selectPreset(preset.id).start(seed = 3)
        val context = session.context
        val state = AutoDeployment.start(context, seed = 3)
        val onMap =
            state.counters
                .filterValues { it is CounterLocation.OnMap }
                .keys
                .groupBy { state.sideOfOrNull(context.counter(it)!!.nation) }
                .flatMap { (side, ids) -> ids.take(counters[side] ?: 0) }
                .toSet()
        val nation = context.catalog.nations.firstOrNull { owner != null && state.sideOfOrNull(it.id) == owner }
        val owners =
            nation
                ?.let { held ->
                    Victory
                        .objectiveCities(context, state)
                        .filterIndexed { index, _ -> index % step == 0 }
                        .associateWith { held.id }
                }.orEmpty()
        val closing =
            state.copy(
                position = state.position.copy(turn = context.setup.lastTurn),
                counters = state.counters.mapValues { (id, at) -> if (id in onMap) at else CounterLocation.Eliminated },
                cityOwners = state.cityOwners + owners,
            )
        val judged = Victory.endOfTurn(context, closing).state
        // What the engine does when nobody has won.
        val draw = GameResult.Drawn(context.setup.lastTurn, DrawReason.CAMPAIGN_OVER)
        return session to if (judged.result == null) judged.copy(result = draw) else judged
    }

    @Test
    fun theEndsOfAGame() {
        val presets = library.setups.first().presets
        val withKeyCities =
            presets.first {
                it.config.cityVictory.conditions
                    .any { city -> city is CityVictoryCondition.HoldAll }
            }
        val withoutThem = presets.first { it != withKeyCities }
        val even = mapOf(Side.AXIS to 20, Side.WESTERN_ALLIES to 12, Side.USSR to 10)
        val ends =
            mapOf(
                "victory-annihilation" to ended(withoutThem, mapOf(Side.AXIS to 20)),
                "defeat-annihilation" to ended(withoutThem, mapOf(Side.WESTERN_ALLIES to 12)),
                "victory-force-ratio" to ended(withoutThem, mapOf(Side.AXIS to 24, Side.WESTERN_ALLIES to 6)),
                "defeat-force-ratio" to ended(withoutThem, mapOf(Side.AXIS to 6, Side.WESTERN_ALLIES to 18)),
                "victory-key-cities" to ended(withKeyCities, even, owner = Side.AXIS),
                "defeat-key-cities" to ended(withKeyCities, even, owner = Side.WESTERN_ALLIES),
                "victory-end-goal" to ended(withoutThem, even, owner = Side.AXIS),
                "defeat-end-goal" to ended(withoutThem, even, owner = Side.WESTERN_ALLIES),
                // Neutral hands keep both coalitions short of their goal.
                "draw" to ended(withoutThem, even, owner = Side.NEUTRAL, step = 2),
            )
        for ((name, end) in ends) {
            val (session, state) = end
            val won = GameOverSummary.of(session, state).youWon
            assertEquals(
                name.substringBefore('-'),
                if (won == null) {
                    "draw"
                } else if (won) {
                    "victory"
                } else {
                    "defeat"
                },
            )
            val taken = Victory.objectiveCities(session.context, state).take(2)
            for ((shown, look) in listOf("end", "details").flatMap { shown -> looks.map { shown to it } }) {
                val more = if (look.language == AppLanguage.SPANISH) "Más información" else "More information"
                draw("$shown-$name", look, prepare = { if (shown == "details") it.node(more)!!.click() }) {
                    Box(Modifier.background(AppColors.background)) {
                        GameOverScreen(
                            session,
                            state,
                            takenLastTurn = if (name == "draw") emptyList() else taken,
                            endings = endings[session.context.setup.id],
                            onNewGame = {},
                            onMenu = {},
                        )
                    }
                }
            }
        }
    }

    private companion object {
        /** The width of the panel beside the board. */
        const val PANEL_WIDTH_DP = 300
    }
}

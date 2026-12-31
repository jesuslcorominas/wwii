package com.jesuslcorominas.mesademando.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.board.BoardData
import com.jesuslcorominas.mesademando.ui.board.RealData
import com.jesuslcorominas.mesademando.ui.board.play.CombatInteraction
import com.jesuslcorominas.mesademando.ui.board.play.CombatOptions
import com.jesuslcorominas.mesademando.ui.board.play.CombatPanel
import com.jesuslcorominas.mesademando.ui.board.play.CombatSelection
import com.jesuslcorominas.mesademando.ui.board.play.CombatView
import com.jesuslcorominas.mesademando.ui.board.play.MoveInteraction
import com.jesuslcorominas.mesademando.ui.board.play.MovementPanel
import com.jesuslcorominas.mesademando.ui.board.play.PlayLog
import com.jesuslcorominas.mesademando.ui.board.play.RealGames
import com.jesuslcorominas.mesademando.ui.board.play.Selection
import com.jesuslcorominas.mesademando.ui.board.play.WarDialog
import com.jesuslcorominas.mesademando.ui.game.GameHud
import com.jesuslcorominas.mesademando.ui.game.GameMenu
import com.jesuslcorominas.mesademando.ui.game.hud.HexDetail
import com.jesuslcorominas.mesademando.ui.game.hud.HexDetailPanel
import com.jesuslcorominas.mesademando.ui.game.hud.HudPanel
import com.jesuslcorominas.mesademando.ui.game.hud.ObjectivesPanel
import com.jesuslcorominas.mesademando.ui.game.hud.ObjectivesSummary
import com.jesuslcorominas.mesademando.ui.game.hud.PhaseAdvance
import com.jesuslcorominas.mesademando.ui.navigation.WindowWidthClassProvider
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.NewGameScreen
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import com.jesuslcorominas.mesademando.ui.rulebook.ChapterId
import com.jesuslcorominas.mesademando.ui.rulebook.Rulebook
import com.jesuslcorominas.mesademando.ui.rulebook.RulebookScreen
import com.jesuslcorominas.mesademando.ui.rulebook.RulebookSource
import com.jesuslcorominas.mesademando.ui.saves.SaveStatus
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialDefinition
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The screens in English, with the names of the data in English: none of the Spanish ones that change is left, no
 * word is broken and no text is cut, from the smallest phone to a wide window. Some images are kept in
 * `build/reports/english-names/` to look at.
 */
class EnglishNamesScenesTest {
    private val outputDir = File("build/reports/english-names")
    private val library = TestData.library()
    private val english = library.inLanguage("en")

    /** The names of the data that are not the same in English. */
    private val spanish: List<Regex> by lazy {
        library.setups
            .zip(english.setups)
            .flatMap { (before, after) ->
                before.catalog.nations
                    .map { it.name }
                    .zip(after.catalog.nations.map { it.name }) +
                    before.map.territories
                        .map { it.name }
                        .zip(after.map.territories.map { it.name }) +
                    before.map.hexes
                        .mapNotNull { it.city?.name }
                        .zip(after.map.hexes.mapNotNull { it.city?.name }) +
                    before.presets.map { it.name }.zip(after.presets.map { it.name }) +
                    listOf(
                        before.map.name to after.map.name,
                        before.setup.name to after.setup.name,
                        before.setup.description.orEmpty() to after.setup.description.orEmpty(),
                    )
            }.filter { (before, after) -> before != after }
            .map { (before, _) -> before }
            .distinct()
            .map { Regex("(?<!\\p{L})${Regex.escape(it)}(?!\\p{L})") }
    }

    private class Look(
        val widthDp: Int,
        val heightDp: Int,
        val scalePercent: Int,
    ) {
        /** The width of what a panel of the board shows: beside the map in a wide window, below it in a tall one. */
        val panelDp = if (widthDp > heightDp) SIDE_PANEL_TEXT_DP else widthDp - 2 * PANEL_PADDING_DP

        /** Whether [text], cut or broken, is one of the interface and not of the data, known not to fit in this look. */
        fun excuses(text: String): Boolean =
            when (text.replace("|", "")) {
                "Western Allies · your turn" -> widthDp in listOf(360, 390)
                "Axis · your turn", "USSR · your turn" -> widthDp == 360 && scalePercent == 130
                else -> false
            }

        override fun toString() = "${widthDp}x$heightDp-$scalePercent"
    }

    private val looks =
        listOf(360 to 800, 390 to 844, 640 to 900, 840 to 700, 1280 to 800).flatMap { (width, height) ->
            listOf(100, 130).map { Look(width, height, it) }
        }

    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    /** Shows [content] in every look; [play] goes through what it can show, checking each time with its argument. */
    private fun check(
        name: String,
        content: @Composable (Look) -> Unit,
        play: ImageComposeScene.(check: () -> Unit) -> Unit = { it() },
    ) {
        val wrong =
            looks.flatMap { look ->
                composed(AppLanguage.ENGLISH, look.widthDp, look.heightDp, look.scalePercent, {
                    WindowWidthClassProvider { content(look) }
                }) { scene ->
                    val found = mutableListOf<String>()
                    var shown = 0
                    scene.play {
                        val labels = scene.labels()
                        shown += labels.size
                        found +=
                            labels.filter { label -> spanish.any { it.containsMatchIn(label) } }.map { "Spanish: $it" }
                        found += scene.brokenWords().filterNot(look::excuses).map { "broken: $it" }
                        found += scene.cutTexts().filterNot(look::excuses).map { "cut: $it" }
                    }
                    scene.save(outputDir.resolve("$name-$look.png"))
                    assertTrue(shown > 0, "$name draws nothing")
                    found.distinct().map { "$name $look, $it" }
                }
            }
        assertEquals(emptyList(), wrong)
    }

    @Composable
    private fun Panel(
        look: Look,
        /** Whether [content] already leaves the padding of the panel around itself. */
        padded: Boolean = false,
        content: @Composable () -> Unit,
    ) = Column(Modifier.width((look.panelDp + if (padded) 2 * PANEL_PADDING_DP else 0).dp)) { content() }

    private fun ImageComposeScene.press(label: String) {
        nodes()
            .first { label in it.labels && it.config.getOrNull(SemanticsActions.OnClick) != null }
            .click()
        settle()
    }

    /** The whole campaign with every side played by a person. */
    private fun campaign(): GameSession {
        val initial = NewGameModel.initial(english)
        return initial.seats.keys
            .fold(initial) { model, side -> model.selectSeat(side, Seat.YOU) }
            .start(seed = 21)
    }

    @Test
    fun theNamesToLookForAreThere() {
        for (name in listOf("Alemania", "Moscú", "Marruecos francés", "Clásico", "Francia 1940")) {
            assertTrue(spanish.any { it.matches(name) }, name)
        }
        assertTrue(spanish.none { it.containsMatchIn("Kiev") })
    }

    @Test
    fun newGame() =
        check("new-game", { NewGameScreen(english, {}, {}) }) { check ->
            for (setup in english.setups) {
                press(setup.setup.name)
                for (preset in setup.presets) {
                    press(preset.name)
                    check()
                }
            }
        }

    /** The deployment of every side, with all its nations, in the whole game screen. */
    @Test
    fun deployment() {
        val session = campaign()
        val data: BoardData = runBlocking { BoardData.forGame(session.context) { RealData.read(it) } }
        val logs = mutableListOf(PlayLog.of(session.context, session.initialState))
        repeat(session.sides.size - 1) {
            var log = logs.last()
            for (place in AutoDeployment.placeActive(log.context, log.state)) {
                log = (log.apply(place) as PlayLog.Step.Applied).log
            }
            logs += (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        val told = mutableSetOf<String>()
        for (log in logs) {
            check("deployment-${log.state.activeSide}", {
                GameHud(data, session, log, compute = Dispatchers.Unconfined) {}
            }) { check ->
                check()
                told += labels()
            }
        }
        for (nation in listOf("Soviet Union", "United Kingdom")) assertTrue(told.any { nation in it }, "$told")
    }

    /** The summary (the turn of the others) and the objectives in the whole game screen, in a phase that leaves the panel to them. */
    @Test
    fun boardPanels() {
        val session = campaign()
        val data = runBlocking { BoardData.forGame(session.context) { RealData.read(it) } }
        val start = session.initialState
        var log = PlayLog.of(session.context, start, AutoDeployment.actions(session.context, start))
        while (log.state.phase != StandardRuleset.COMBAT) {
            log = (PhaseAdvance.advance(log) as PhaseAdvance.Outcome.Advanced).log
        }
        // The other sides deployed after the first one, which plays here: the summary starts as the card of
        // their turn, until it is closed.
        val titles = listOf("Since your last turn", "Objectives")
        for ((panel, title) in listOf(HudPanel.Summary, HudPanel.Objectives).zip(titles)) {
            check("board-$panel", {
                GameHud(data, session, log, panel, compute = Dispatchers.Unconfined) {}
            }) { check ->
                check()
                assertEquals(listOf(title), labels().filter { it in titles }, "$panel")
            }
        }
    }

    @Test
    fun objectives() {
        for (setup in english.setups) {
            for (preset in setup.presets) {
                val model = NewGameModel.initial(english, setup.setup.id).selectPreset(preset.id)
                val session = model.start(seed = 3)
                val state = AutoDeployment.start(session.context, seed = 3)
                val summary = ObjectivesSummary.of(session.context, state, session.sides)
                check("objectives-${setup.setup.id}-${preset.id}", { look ->
                    Panel(look) { Column { ObjectivesPanel(summary, session.context, {}, {}) } }
                }) { check ->
                    press("How to win")
                    check()
                }
            }
        }
    }

    /** The detail of a hex of every city and of every territory. */
    @Test
    fun hexes() {
        val context = RealGames.context(RealGames.CLASSIC, "en")
        val state = AutoDeployment.start(context, seed = 3)
        val cities = context.map.hexes.filter { it.city != null }
        val territories = context.map.territories.mapNotNull { t -> context.map.hexesOf(t.id).firstOrNull() }
        val details = (cities.map { it.coord } + territories).map { HexDetail.of(context, state, it)!! }
        var detail by mutableStateOf(details.first())
        check("hexes", { look -> Panel(look) { Column { HexDetailPanel(context, detail) {} } } }) { check ->
            for (next in details) {
                detail = next
                repeat(2) { render(it.toLong()).close() }
                check()
            }
        }
    }

    @Test
    fun combat() {
        for (ruleset in listOf(RealGames.CLASSIC, RealGames.ADVANCED)) {
            val log = RealGames.atCombat(ruleset, language = "en")
            val interaction = CombatInteraction(setOf(log.state.activeSide))
            val declared =
                CombatOptions.targets(log.context, log.state).map {
                    interaction.tap(log, CombatSelection.None, it, true).selection
                }
            assertTrue(declared.isNotEmpty())
            var selection by mutableStateOf(declared.first())
            check("combat-$ruleset", { look ->
                Panel(look, padded = true) {
                    val panel = CombatView.of(log.context, log.state, selection).panel
                    CombatPanel(log.context, RealData.board.style, panel, AnimationLevel.NONE, {}, {}, {}, {}, {})
                }
            }) { check ->
                for (next in declared) {
                    selection = next
                    repeat(2) { render(it.toLong()).close() }
                    check()
                }
            }
        }
    }

    /** Moving a counter of each nation of every side, and the wars it may bring. */
    @Test
    fun movement() {
        val (context, state) = RealGames.atMovement(RealGames.CLASSIC, language = "en")
        val log = PlayLog.of(context, state)
        val interaction = MoveInteraction(setOf(state.activeSide))
        val selections =
            context.map.hexes
                .map { interaction.tap(log, Selection.None, it.coord, true).selection }
                .filter { it != Selection.None }
                .distinct()
        assertTrue(selections.isNotEmpty())
        var selection by mutableStateOf(selections.first())
        check("movement", { look ->
            Panel(look, padded = true) {
                MovementPanel(context, RealData.board.style, selection, true, {}, {}, {}, {}, {})
            }
        }) { check ->
            for (next in selections) {
                selection = next
                repeat(2) { render(it.toLong()).close() }
                check()
            }
        }
        check("war", { WarDialog(context, context.catalog.nations.map { it.id }, {}, {}) })
    }

    @Test
    fun gameMenu() {
        val session = campaign()
        check("game-menu", {
            Box(Modifier.fillMaxSize()) { GameMenu(session, SaveStatus.Saved(0), 120_000, {}, {}, {}) }
        })
    }

    @Test
    fun rulebook() {
        val tutorial = TutorialDefinition.decode(TutorialFiles.real()).resolve(library).inLibrary(english)
        val campaign = english.setups.first()
        check("rulebook", { RulebookScreen(campaign, {}, tutorial) })
        for (preset in campaign.presets) {
            val source =
                RulebookSource(
                    preset.config,
                    campaign.presets.map { it.config },
                    campaign.map,
                    campaign.catalog,
                    campaign.setup,
                )
            val chapters = Rulebook.chapters(source)
            for (chapter in ChapterId.entries) {
                check("rulebook-${preset.id}-$chapter", { Rulebook(chapters, onBack = {}, opened = chapter) })
            }
        }
    }

    /** The guided game is the same one named in English. */
    @Test
    fun theTutorialIsTheSameGame() {
        val own = TutorialDefinition.decode(TutorialFiles.real()).resolve(library)
        val named = own.inLibrary(english)

        assertEquals(own.session().initialState, named.session().initialState)
        assertEquals(own.setup.setup.id, named.setup.setup.id)
        assertEquals(
            "Germany",
            named
                .session()
                .context.catalog.nations
                .first()
                .name,
        )
    }

    private companion object {
        const val PANEL_PADDING_DP = 16

        /** The panel beside the map, of 300 dp, without its padding. */
        const val SIDE_PANEL_TEXT_DP = 300 - 2 * PANEL_PADDING_DP
    }
}

package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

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
                        val shown = wholePercents(odds)
                        val exact = listOf(engine.odds.attackerWins, engine.odds.noEffect, engine.odds.defenderWins)
                        assertEquals(100, shown.sum())
                        shown.zip(exact).forEach { (whole, share) -> assertTrue(abs(whole - share * 100) < 1) }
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
        val owed = idle.highlights.zoneOfControl
        assertEquals(CombatOptions.targets(log.context, log.state) - owed, idle.highlights.reach)
        assertEquals(
            Combat
                .openObligations(log.context, log.state)
                .values
                .flatten()
                .toSet(),
            idle.highlights.zoneOfControl,
        )
        assertEquals(Combat.openObligations(log.context, log.state).size, idle.panel.obligations.size)

        val selection = declarations(log).first { it.legal != null }
        val view = CombatView.of(log.context, log.state, selection)
        assertEquals(selection.targets.toSet(), view.highlights.attacked.keys)
        assertEquals(selection.attackers.map { log.state.hexOf(it) }.toSet(), view.highlights.selected)
        assertTrue(selection.targets.none { it in view.highlights.reach })
    }

    @Test
    fun theWholePercentagesAddUpToAHundred() {
        val sixth = 1.0 / 6
        assertEquals(listOf(17, 17, 66), wholePercents(listOf(sixth, sixth, 4 * sixth)))
        assertEquals(listOf(34, 33, 33), wholePercents(listOf(1.0 / 3, 1.0 / 3, 1.0 / 3)))
        assertEquals(listOf(100, 0, 0), wholePercents(listOf(1.0, 0.0, 0.0)))
    }

    /**
     * [target] with every empty land hex around it taken by friends of its defenders, brought from away
     * from the front: a beaten defender can only retreat through them, and they throw their stand checks.
     */
    private fun surrounded(
        log: PlayLog,
        target: HexCoord,
    ): GameState? {
        val context = log.context
        var state = log.state
        val side = state.sideOfOrNull(context.counter(state.countersAt(target).first())!!.nation) ?: return null
        val targets = CombatOptions.targets(context, state)
        val friends =
            state.counters.entries
                .sortedBy { it.key.value }
                .mapNotNull { (id, location) ->
                    val hex = (location as? CounterLocation.OnMap)?.hex ?: return@mapNotNull null
                    val counter = context.counter(id)!!
                    val away = targets.none { it == hex || it.isAdjacentTo(hex) }
                    val friend = state.sideOfOrNull(counter.nation) == side && state.isAtWar(counter.nation)
                    id.takeIf { away && friend && counter.type == CounterType.LAND }
                }.iterator()
        val empty =
            context.map
                .neighborsInMap(target)
                .filter { it.terrain == Terrain.LAND && state.countersAt(it.coord).isEmpty() }
        if (empty.isEmpty()) return null
        for (hex in empty) {
            if (!friends.hasNext()) return null
            state = state.withCounter(friends.next(), CounterLocation.OnMap(hex.coord))
        }
        return state
    }

    @Test
    fun theResultShowsTheStandChecksOfTheFriendsARetreatGoesThrough() {
        val base = RealGames.atCombat(RealGames.ADVANCED)
        for (target in CombatOptions.targets(base.context, base.state).sortedBy { it.q * 1000 + it.r }) {
            val placed = surrounded(base, target) ?: continue
            for (seed in 1L..MAX_SEED) {
                val log = PlayLog.of(base.context, placed.copy(rng = RngState.seeded(seed)))
                val declaring =
                    CombatInteraction(
                        setOf(log.state.activeSide),
                    ).tap(log, CombatSelection.None, target, true).selection
                if (declaring !is CombatSelection.Declaring) break
                val legal = declaring.legal ?: break
                val step = log.apply(declaring.action) as PlayLog.Step.Applied
                val checks = step.events.filterIsInstance<CombatEvent.StandCheck>()
                if (checks.none { !it.held }) continue
                val result =
                    CombatInteraction(setOf(log.state.activeSide)).stopRolling(
                        CombatInteraction(setOf(log.state.activeSide)).rolled(legal.battle, step.events, log.state),
                    )
                val outcome =
                    assertIs<CombatPanelModel.Stage.Played>(
                        CombatView.of(step.log.context, step.log.state, result).panel.stage,
                    ).outcome
                assertEquals(checks.map { it.counter to it.held }, outcome.standChecks.map { it.counter to it.held })
                assertEquals(checks.map { it.face }, outcome.standChecks.map { it.face })
                for (check in outcome.standChecks.filter { !it.held }) {
                    val fate: CounterId = check.counter
                    when (check.fate) {
                        CombatPanelModel.StandCheck.Fate.ELIMINATED ->
                            assertEquals(CounterLocation.Eliminated, step.log.state.locationOf(fate))
                        CombatPanelModel.StandCheck.Fate.RETREATED ->
                            assertTrue(step.log.state.locationOf(fate) != placed.locationOf(fate))
                        null -> fail("A failed stand check of $fate with no retreat or elimination")
                    }
                }
                assertTrue(!outcome.noLosses)
                return
            }
        }
        fail("No retreat through friends that fail their stand check on the real board")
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
                val rolling =
                    CombatInteraction(
                        setOf(log.state.activeSide),
                    ).rolled(legal.battle, step.events, log.state)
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
                // Every counter the engine eliminated or retreated shows: those of the battle, and the friends
                // a retreat went through that did not hold.
                val fell = { fate: CombatPanelModel.StandCheck.Fate ->
                    outcome.standChecks.filter { it.fate == fate }.map { it.counter }
                }
                assertEquals(
                    eliminated.toSet(),
                    (
                        outcome.attackersEliminated + outcome.defendersEliminated +
                            fell(CombatPanelModel.StandCheck.Fate.ELIMINATED)
                    ).toSet(),
                )
                for (id in outcome.attackersEliminated + outcome.defendersEliminated) {
                    assertEquals(CounterLocation.Eliminated, step.log.state.locationOf(id))
                }
                val retreated =
                    step.events
                        .filterIsInstance<CombatEvent.CounterRetreated>()
                        .map { it.counter }
                        .toSet()
                assertEquals(
                    retreated,
                    (
                        outcome.attackersRetreated + outcome.defendersRetreated +
                            fell(CombatPanelModel.StandCheck.Fate.RETREATED)
                    ).toSet(),
                )
                retreats = retreats || retreated.isNotEmpty()
            }
            if (retreats) return
        }
        assertTrue(retreats, "no retreat in 40 seeds")
    }

    @Test
    fun theDiceRollForTheChosenAnimationAndShowTheSystemsFaces() {
        assertEquals(900, DiceRoll.durationMillis(AnimationLevel.FULL))
        assertEquals(450, DiceRoll.durationMillis(AnimationLevel.FAST))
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

    private companion object {
        const val MAX_SEED = 200L
    }
}

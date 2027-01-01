package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.nation.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** The taps of the combat phase on real games of Europe 1939, with both presets. */
class CombatInteractionTest {
    private val presets = listOf(RealGames.CLASSIC, RealGames.ADVANCED)

    private fun interactionFor(log: PlayLog) = CombatInteraction(setOf(log.state.activeSide))

    private fun declaring(
        log: PlayLog,
        hex: HexCoord,
    ): CombatSelection.Declaring =
        assertIs<CombatSelection.Declaring>(interactionFor(log).tap(log, CombatSelection.None, hex, true).selection)

    private fun hexOf(
        state: GameState,
        id: CounterId,
    ) = (state.locationOf(id) as CounterLocation.OnMap).hex

    @Test
    fun aTapOnATargetProposesTheAttackWithTheEnginesPreview() {
        for (preset in presets) {
            val log = RealGames.atCombat(preset)
            val targets = CombatOptions.targets(log.context, log.state)
            assertTrue(targets.isNotEmpty(), preset)
            for (hex in targets) {
                val selection = declaring(log, hex)
                assertEquals(listOf(hex), selection.targets)
                assertEquals(CombatOptions.proposal(log.context, log.state, listOf(hex)), selection.attackers)
                assertEquals(Combat.preview(log.context, log.state, selection.action), selection.preview)
            }
        }
    }

    @Test
    fun everyCombatThatCanBeRolledIsAcceptedByTheEngine() {
        for (preset in presets) {
            val log = RealGames.atCombat(preset)
            var legal = 0
            for (hex in CombatOptions.targets(log.context, log.state)) {
                val selection = declaring(log, hex)
                val first = interactionFor(log).confirm(selection)
                // An attack that brings a nation into the war goes through the dialog first.
                val outcome =
                    (first.selection as? CombatSelection.ConfirmWar)?.let { interactionFor(log).confirm(it) } ?: first
                val effect = outcome.effect
                if (selection.legal == null) {
                    // Not legal: «Roll the dice» does nothing.
                    assertEquals(CombatEffect.Nothing, effect)
                    continue
                }
                legal++
                val apply = assertIs<CombatEffect.Apply>(effect)
                assertEquals(selection.legal!!.battle, apply.battle)
                assertIs<PlayLog.Step.Applied>(log.apply(apply.action), "$preset $hex")
            }
            assertTrue(legal > 0, preset)
        }
    }

    @Test
    fun ownCountersAndTargetsAreAddedAndTakenOut() {
        val log = RealGames.atCombat(RealGames.CLASSIC)
        val interaction = interactionFor(log)
        val hex = CombatOptions.targets(log.context, log.state).first { declaring(log, it).attackers.size >= 2 }
        val start = declaring(log, hex)
        val first = start.attackers.first()

        val without =
            assertIs<CombatSelection.Declaring>(interaction.tap(log, start, hexOf(log.state, first), true).selection)
        assertEquals(start.attackers - first, without.attackers)
        val back =
            assertIs<CombatSelection.Declaring>(interaction.tap(log, without, hexOf(log.state, first), true).selection)
        assertEquals((start.attackers - first) + first, back.attackers)
        assertEquals(Combat.preview(log.context, log.state, back.action), back.preview)

        // Taking out the only target leaves nothing selected; a hex that is nothing to the combat too.
        assertEquals(CombatSelection.None, interaction.tap(log, start, hex, true).selection)
        val far =
            log.context.map.hexes.first {
                it.coord !in CombatOptions.targets(log.context, log.state) &&
                    log.state.countersAt(it.coord).isEmpty()
            }
        assertEquals(CombatSelection.None, interaction.tap(log, start, far.coord, true).selection)
    }

    @Test
    fun anotherEnemyHexIsAddedAsATarget() {
        val log = RealGames.atCombat(RealGames.ADVANCED)
        val interaction = interactionFor(log)
        val obligations = Combat.openObligations(log.context, log.state)
        // A counter obliged by two hexes: under every zone engaged, alone against one of them is not legal.
        val (_, hexes) = obligations.entries.first { it.value.size >= 2 }
        val one = declaring(log, hexes[1])
        val both = assertIs<CombatSelection.Declaring>(interaction.tap(log, one, hexes[0], true).selection)
        assertEquals(listOf(hexes[1], hexes[0]), both.targets)
        assertEquals(Combat.preview(log.context, log.state, both.action), both.preview)
    }

    @Test
    fun nothingIsDeclaredOutOfTheCombatPhaseOrInAnotherSidesTurn() {
        val (context, movement) = RealGames.atMovement(RealGames.CLASSIC)
        val atMovement = PlayLog.of(context, movement)
        val combat = RealGames.atCombat(RealGames.CLASSIC)
        val hex = CombatOptions.targets(combat.context, combat.state).first()

        assertFalse(interactionFor(atMovement).canPlay(atMovement))
        assertEquals(
            CombatSelection.None,
            interactionFor(atMovement).tap(atMovement, CombatSelection.None, hex, true).selection,
        )
        val notHuman = CombatInteraction(humanSides = emptySet())
        assertFalse(notHuman.canPlay(combat))
        assertEquals(CombatSelection.None, notHuman.tap(combat, CombatSelection.None, hex, true).selection)
        // The movement interaction does not play the combat phase either.
        assertFalse(MoveInteraction(setOf(combat.state.activeSide)).canPlay(combat))
    }

    @Test
    fun belowThePlayZoomATapOnlyZoomsIn() {
        val log = RealGames.atCombat(RealGames.CLASSIC)
        val hex = CombatOptions.targets(log.context, log.state).first()

        val outcome = interactionFor(log).tap(log, CombatSelection.None, hex, closeEnough = false)

        assertEquals(CombatSelection.None, outcome.selection)
        assertEquals(CombatEffect.ZoomTo(hex), outcome.effect)
    }

    @Test
    fun theFirstObligationIsProposedAndFulfillingItRemovesIt() {
        for (preset in presets) {
            val log = RealGames.atCombat(preset)
            val obligations = Combat.openObligations(log.context, log.state)
            val (obliged, open) = obligations.entries.first()

            val proposed = assertIs<CombatSelection.Declaring>(interactionFor(log).pickObligation(log).selection)
            val first = open.first { Combat.canAttackAlone(log.context, log.state, obliged, it) }
            assertEquals(listOf(first), proposed.targets)
            // The tap on the obliged counter proposes the same combat.
            assertEquals(
                proposed,
                interactionFor(log).tap(log, CombatSelection.None, hexOf(log.state, obliged), true).selection,
            )

            val legal =
                obligations.entries.firstNotNullOf { (counter, hexes) ->
                    val selection = declaring(log, hexes.first())
                    selection.takeIf { it.legal != null && counter in it.attackers }
                }
            val after = assertIs<PlayLog.Step.Applied>(log.apply(legal.action)).log
            val left = Combat.openObligations(after.context, after.state)
            assertTrue(left.size < obligations.size, preset)
            assertTrue(legal.attackers.none { it in left }, preset)
        }
    }

    @Test
    fun anObligationProposesItsFirstTargetThatTheCounterAloneCanAttack() {
        for (preset in presets) {
            val base = RealGames.atCombat(preset)
            val context = base.context
            val (obliged, open) = Combat.openObligations(context, base.state).entries.first()
            val at = hexOf(base.state, obliged)
            // An enemy aircraft alone next to the obliged counter, first in its list of targets.
            val enemyAir =
                base.state.counters.keys.sortedBy { it.value }.first { id ->
                    val counter = context.counter(id)!!
                    counter.type == CounterType.AIR &&
                        base.state.isAtWar(counter.nation) &&
                        base.state.sideOfOrNull(counter.nation) != base.state.activeSide
                }
            val airHex =
                context.map.hexes
                    .map { it.coord }
                    .sortedBy { it.q * 1000 + it.r }
                    .first {
                        it.isAdjacentTo(at) &&
                            context.map.hex(it)!!.terrain == Terrain.LAND &&
                            base.state.countersAt(it).isEmpty()
                    }
            val placed = base.state.withCounter(enemyAir, CounterLocation.OnMap(airHex))
            val mustAttack = placed.movement.mustAttack + (obliged to listOf(airHex) + open)
            val log = PlayLog.of(context, placed.copy(movement = placed.movement.copy(mustAttack = mustAttack)))
            val obligations = Combat.openObligations(log.context, log.state)
            assertEquals(airHex, obligations.getValue(obliged).first(), preset)
            assertFalse(Combat.canAttackAlone(log.context, log.state, obliged, airHex), preset)

            val proposed = assertIs<CombatSelection.Declaring>(interactionFor(log).pickObligation(log).selection)
            val first = open.first { Combat.canAttackAlone(log.context, log.state, obliged, it) }
            assertEquals(listOf(first), proposed.targets)
            assertNotNull(proposed.legal, preset)
            assertEquals(
                proposed,
                interactionFor(log).tap(log, CombatSelection.None, at, true).selection,
            )
        }
    }

    @Test
    fun aCombinedAttackIsTheEnginesBattleOfOneSurfaceCounterAndOneAircraft() {
        val setup = RealCombats.combined(RealGames.CLASSIC)
        val log = setup.log
        val target = setup.target
        val surface = setup.surface!!
        val air = setup.air!!
        val interaction = interactionFor(log)
        val surfaceOnly =
            assertIs<CombatSelection.Declaring>(interaction.tap(log, CombatSelection.None, target, true).selection)
        assertTrue(surface in surfaceOnly.attackers)
        assertFalse(air in surfaceOnly.attackers, "the proposal never turns into a combined attack")

        val pair =
            CombatSelection.Declaring(
                log.state.activeSide,
                listOf(target),
                listOf(surface, air),
                Combat.preview(
                    log.context,
                    log.state,
                    GameAction.DeclareCombat(log.state.activeSide, listOf(target), listOf(surface, air)),
                ),
            )
        val legal = assertIs<CombatPreview.Legal>(pair.preview)
        assertEquals(BattleKind.COMBINED, legal.battle.kind)
        val model = CombatPanelModel.of(log.context, log.state, pair, emptyList())
        val stage = assertIs<CombatPanelModel.Stage.Declaring>(model.stage)
        assertEquals(BattleKind.COMBINED, stage.kind)
        assertEquals(legal.battle.attackers, stage.attackers)
        // Composed by taps: the aircraft added to the surface counter alone.
        val alone =
            CombatSelection.Declaring(
                log.state.activeSide,
                listOf(target),
                listOf(surface),
                Combat.preview(
                    log.context,
                    log.state,
                    GameAction.DeclareCombat(log.state.activeSide, listOf(target), listOf(surface)),
                ),
            )
        val tapped =
            assertIs<CombatSelection.Declaring>(interaction.tap(log, alone, hexOf(log.state, air), true).selection)
        assertEquals(pair, tapped)
    }

    @Test
    fun anAttackThatBringsANationIntoTheWarAsksFirst() {
        val base = RealGames.atCombat(RealGames.CLASSIC)
        val context = base.context
        val state = base.state
        val own =
            state.counters.keys.sortedBy { it.value }.first { id ->
                val counter = context.counter(id)!!
                counter.type == CounterType.LAND &&
                    state.sideOfOrNull(counter.nation) == state.activeSide &&
                    state.locationOf(id) is CounterLocation.OnMap &&
                    !state.combat.hasFought(id)
            }
        for ((id, location) in state.counters.entries.sortedBy { it.key.value }) {
            val hex = (location as? CounterLocation.OnMap)?.hex ?: continue
            val nation = context.counter(id)!!.nation
            if (state.sideOfOrNull(nation) != Side.NEUTRAL || state.isAtWar(nation)) continue
            val spot =
                context.map.hexes.firstOrNull {
                    it.coord.isAdjacentTo(hex) && it.terrain == Terrain.LAND && state.countersAt(it.coord).isEmpty()
                } ?: continue
            val log = PlayLog.of(context, state.withCounter(own, CounterLocation.OnMap(spot.coord)))
            val interaction = interactionFor(log)
            val selection = interaction.tap(log, CombatSelection.None, hex, true).selection
            val declaring = selection as? CombatSelection.Declaring ?: continue
            val legal = declaring.legal ?: continue
            val wars = legal.events.filterIsInstance<DiplomacyEvent.NationEnteredWar>().map { it.nation }
            if (wars.isEmpty()) continue

            val asked = interaction.confirm(declaring)
            val dialog = assertIs<CombatSelection.ConfirmWar>(asked.selection)
            assertEquals(CombatEffect.Nothing, asked.effect)
            assertEquals(wars, dialog.nations)
            assertEquals(declaring, interaction.cancel(dialog).selection)
            val confirmed = interaction.confirm(dialog)
            val apply = assertIs<CombatEffect.Apply>(confirmed.effect)
            assertEquals(declaring.action, apply.action)
            assertEquals(legal.battle, apply.battle)
            return
        }
        fail("No neutral to attack on the real board")
    }

    @Test
    fun aWonCombatWithRetreatProposesTheAdvanceAndPlaysIt() {
        val base = RealGames.atCombat(RealGames.ADVANCED)
        for (seed in 1L..300L) {
            val log = PlayLog.of(base.context, base.state.copy(rng = RngState.seeded(seed)))
            val interaction = interactionFor(log)
            for (hex in CombatOptions.targets(log.context, log.state)) {
                val declaring = declaring(log, hex)
                val legal = declaring.legal ?: continue
                val step = assertIs<PlayLog.Step.Applied>(log.apply(declaring.action))
                val after = step.log
                if (after.state.combat.pendingAdvance == null) continue

                // The dice roll, then the result shows; «Continue» proposes the advance.
                val rolling =
                    assertIs<CombatSelection.Rolling>(interaction.rolled(legal.battle, step.events, log.state))
                assertIs<CombatSelection.Result>(interaction.stopRolling(rolling))
                val advancing = assertIs<CombatSelection.Advancing>(interaction.next(after))
                val open = after.state.combat.pendingAdvance!!
                assertTrue(advancing.counter in open.counters && advancing.hex in open.hexes)

                // Another surviving attacker, if any, takes its place.
                val other =
                    open.counters.firstOrNull {
                        it != advancing.counter &&
                            after.state.locationOf(it) is CounterLocation.OnMap
                    }
                if (other != null) {
                    val changed = interaction.tap(after, advancing, hexOf(after.state, other), true).selection
                    if (changed is CombatSelection.Advancing) assertEquals(other, changed.counter)
                }

                val apply = assertIs<CombatEffect.Apply>(interaction.confirm(advancing).effect)
                val advanced = assertIs<PlayLog.Step.Applied>(after.apply(apply.action)).log
                assertEquals(CounterLocation.OnMap(advancing.hex), advanced.state.locationOf(advancing.counter))
                // Neither the combat nor the advance can be undone, and the saved game holds both.
                assertFalse(after.canUndo)
                assertFalse(advanced.canUndo)
                assertEquals(log.actions + declaring.action + apply.action, advanced.saved.actions)
                // «Don't advance» leaves nothing selected; the open advance stays until the next combat.
                assertEquals(CombatSelection.None, interaction.cancel(advancing).selection)
                assertNotNull(after.state.combat.pendingAdvance)
                return
            }
        }
        fail("No won combat with an advance in 300 seeds")
    }

    @Test
    fun aCombatPlayedCannotBeUndone() {
        val log = RealGames.atCombat(RealGames.CLASSIC)
        val selection =
            CombatOptions.targets(log.context, log.state).map { declaring(log, it) }.first { it.legal != null }

        val after = assertIs<PlayLog.Step.Applied>(log.apply(selection.action)).log

        assertFalse(log.canUndo)
        assertFalse(after.canUndo)
        assertEquals(after, after.undo())
        assertEquals(log.actions + selection.action, after.saved.actions)
    }

    @Test
    fun aDefenderEliminatedStaysOnTheMapWhileTheDiceRoll() {
        for (preset in presets) {
            assertTrue(eliminatesAndWaitsForTheDice(preset), "No combat that eliminates a defender in $preset")
        }
    }

    /**
     * Plays, as the board does, the first combat of [preset] that eliminates a defender: the map shows it where it
     * was while the dice roll, and gone once they stop. The roll is the engine's one: no die is thrown again and
     * the actions saved are the same.
     */
    private fun eliminatesAndWaitsForTheDice(preset: String): Boolean {
        val base = RealGames.atCombat(preset)
        for (seed in 1L..MAX_SEED) {
            val log = PlayLog.of(base.context, base.state.copy(rng = RngState.seeded(seed)))
            val interaction = interactionFor(log)
            for (hex in CombatOptions.targets(log.context, log.state)) {
                val selection = declaring(log, hex)
                if (selection.legal == null) continue
                val apply = interaction.confirm(selection).effect as? CombatEffect.Apply ?: continue
                val step = assertIs<PlayLog.Step.Applied>(log.apply(apply.action))
                val battle = assertNotNull(apply.battle)
                val defenders = battle.defenders.map { it.id }.toSet()
                val fallen =
                    step.events
                        .filterIsInstance<CombatEvent.CounterEliminated>()
                        .firstOrNull { it.counter in defenders } ?: continue

                val rolling = interaction.rolled(battle, step.events, log.state)
                val shown = interaction.boardState(step.log, rolling)
                assertEquals(CounterLocation.OnMap(fallen.hex), shown.locationOf(fallen.counter), "$preset: rolling")
                assertEquals(log.state, shown, "$preset: the map as before the combat")
                // Taps and back do not stop the dice, nor bring the result early.
                assertEquals(rolling, interaction.tap(step.log, rolling, fallen.hex, true).selection)
                assertEquals(rolling, interaction.cancel(rolling).selection)

                val result = interaction.stopRolling(rolling)
                val after = interaction.boardState(step.log, result)
                assertEquals(CounterLocation.Eliminated, after.locationOf(fallen.counter), "$preset: dice stopped")
                assertEquals(step.log.state, after)
                assertEquals(log.actions + apply.action, step.log.saved.actions, "$preset: the actions saved")
                return true
            }
        }
        return false
    }

    private companion object {
        const val MAX_SEED = 300L
    }
}

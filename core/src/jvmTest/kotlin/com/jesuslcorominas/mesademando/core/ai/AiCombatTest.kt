package com.jesuslcorominas.mesademando.core.ai

import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.cleared
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.placed
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.reserveOf
import com.jesuslcorominas.mesademando.core.ai.Europe1939AiWorld.withoutCountersOf
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.movement.Movement
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The combat phase of the AI on the real map: a German counter next to a Polish one on a city, in a cleared
 * area, in the Axis turn 1. With the classic rules the losers of a combat are eliminated and the AI judges an
 * attack by its expected exchange; with the advanced ones they retreat and it looks at the chance of winning.
 */
class AiCombatTest {
    private val classic = Scene(Europe1939Rulesets.classic)

    @Test
    fun `when losers retreat it attacks only when the chance of winning reaches the level's threshold`() {
        val scene = Scene(Europe1939Rulesets.advanced)
        val state = scene.oneOnCity()
        val odds = scene.odds(state, listOf(scene.city))
        val strict = AiProfiles.NORMAL.copy(minAttackOdds = minOf(1.0, odds + 0.01), lossAversion = 0.0)
        assertTrue(scene.attacksOn(state, strict).isEmpty())
        val willing = AiProfiles.NORMAL.copy(minAttackOdds = maxOf(0.0, odds - 0.01), lossAversion = 0.0)
        assertEquals(listOf(listOf(scene.city)), scene.attacksOn(state, willing).map { it.targets })
    }

    @Test
    fun `when losers are eliminated it attacks below the threshold if the exchange pays`() {
        val state = classic.oneOnCity()
        val odds = classic.odds(state, listOf(classic.city))
        assertTrue(odds < AiProfiles.NORMAL.minAttackOdds, "odds $odds")
        assertTrue(classic.worthAttacking(state, AiProfiles.NORMAL))
        assertEquals(listOf(listOf(classic.city)), classic.attacksOn(state, AiProfiles.NORMAL).map { it.targets })
    }

    @Test
    fun `when losers are eliminated good odds are not enough if the exchange does not pay`() {
        val state = classic.twoOnCity()
        val attackers = listOf(classic.attacker, classic.second)
        assertTrue(classic.odds(state, listOf(classic.city), attackers) >= AiProfiles.NORMAL.minAttackOdds)
        // Every own counter lost weighs so much that even a likely win is a bad exchange.
        val careful = AiProfiles.NORMAL.copy(lossAversion = 100.0)
        assertFalse(classic.worthAttacking(state, careful, attackers))
        assertTrue(classic.attacksOn(state, careful).isEmpty())
        assertFalse(classic.attacksOn(state, AiProfiles.NORMAL).isEmpty(), "a fair exchange is taken")
    }

    @Test
    fun `when losers are eliminated a city counts only if winning leaves its hex empty`() {
        val state =
            classic.inCombat(
                classic.cleared
                    .placed(
                        classic.attacker,
                        classic.spot,
                    ).placed(classic.defenders[0], classic.city)
                    .placed(classic.defenders[1], classic.city),
            )
        val assessment = Assessment(classic.context, state, Side.AXIS, AiProfiles.NORMAL)
        val whole = classic.preview(state, listOf(classic.city), listOf(classic.attacker))
        val targets = listOf(classic.city)
        assertEquals(assessment.citiesValue(targets), assessment.attackCitiesValue(state, whole, targets))
        // A combat that left one of the two on the hex would not take the city.
        val partial = whole.copy(battle = whole.battle.copy(defenders = whole.battle.defenders.take(1)))
        assertEquals(0.0, assessment.attackCitiesValue(state, partial, targets))
    }

    @Test
    fun `what decides is whether the rules eliminate the losers, not which rules they are`() {
        val advanced = Europe1939Rulesets.advanced
        val combat = advanced.config.combat
        val eliminating =
            advanced.copy(config = advanced.config.copy(combat = combat.copy(loser = LoserOutcome.Eliminated)))
        // A threshold no attack reaches: only the exchange can make the AI attack.
        val profile = AiProfiles.NORMAL.copy(minAttackOdds = 1.0)
        val retreating = Scene(advanced)
        assertTrue(retreating.attacksOn(retreating.oneOnCity(), profile).isEmpty())
        val eliminated = Scene(eliminating)
        val state = eliminated.oneOnCity()
        assertTrue(eliminated.worthAttacking(state, profile))
        assertFalse(eliminated.attacksOn(state, profile).isEmpty())
    }

    @Test
    fun `between two targets it prefers the one with a city`() {
        for (preset in Europe1939Rulesets.all) {
            val scene = Scene(preset)
            val state =
                scene.inCombat(
                    scene.cleared
                        .placed(scene.attacker, scene.spot)
                        .placed(scene.defenders[0], scene.city)
                        .placed(scene.defenders[1], scene.other),
                )
            val profile = AiProfiles.NORMAL.copy(minAttackOdds = 0.0, lossAversion = 0.0, cityAttackBonus = 10.0)
            assertEquals(listOf(scene.city), scene.attacksOn(state, profile).first().targets, preset.id)
        }
    }

    @Test
    fun `an attack a zone of control obliges is made whatever its odds, and the phase closes`() {
        val scene = classic
        val from =
            scene.spot
                .neighbors()
                .filter { it.distanceTo(scene.city) == 2 && scene.isPlainLand(it) }
                .minOrNull()
        assertNotNull(from)
        val movement =
            scene.cleared
                .placed(scene.attacker, from)
                .placed(scene.defenders[0], scene.city)
                .copy(position = scene.base.position.copy(phase = StandardRuleset.MOVEMENT))
        val path = assertNotNull(Movement.reachable(scene.context, movement, scene.attacker)?.pathTo(scene.spot))
        val moved =
            assertIs<ActionResult.Applied>(
                scene.engine.apply(movement, GameAction.MoveCounter(Side.AXIS, scene.attacker, path)),
            )
        assertTrue(scene.attacker in moved.state.movement.mustAttack)
        val combat =
            assertIs<ActionResult.Applied>(scene.engine.apply(moved.state, GameAction.EndPhase(Side.AXIS))).state
        assertEquals(StandardRuleset.COMBAT, combat.phase)

        val profile = AiProfiles.NORMAL.copy(minAttackOdds = 1.0, lossAversion = 100.0)
        val phase = HeuristicAi(profile).playPhase(scene.context, combat)
        assertTrue(phase.actions.filterIsInstance<GameAction.DeclareCombat>().any { scene.attacker in it.attackers })
        assertNotEquals(StandardRuleset.COMBAT, phase.state.phase)
    }

    /** The scene with the rules of [preset]. */
    private class Scene(
        preset: RulesPreset,
    ) {
        val context = Europe1939AiWorld.context(preset)
        val engine = GameEngine(context)
        val base = Europe1939AiWorld.afterDeployment(context)
        val city = requireNotNull(context.map.cityHex(CityId("warsaw")))
        val cleared = base.cleared(city, CLEAR_RADIUS).withoutCountersOf("POL")
        val attacker = cleared.reserveOf("DEU").first()
        val second = cleared.reserveOf("DEU")[1]
        val defenders = cleared.reserveOf("POL")

        /** A land hex next to the city from which another land hex without a city is also next. */
        val spot: HexCoord
        val other: HexCoord

        init {
            assertEquals(Side.AXIS, base.activeSide)
            val (first, second) =
                city
                    .neighbors()
                    .filter(::isPlainLand)
                    .sorted()
                    .firstNotNullOf { from ->
                        from
                            .neighbors()
                            .filter { it != city && isPlainLand(it) }
                            .minOrNull()
                            ?.let { from to it }
                    }
            spot = first
            other = second
        }

        /** The German counter next to one Polish counter on the city, in the combat phase. */
        fun oneOnCity(): GameState = inCombat(cleared.placed(attacker, spot).placed(defenders[0], city))

        /** Two German counters next to one Polish counter on the city, in the combat phase. */
        fun twoOnCity(): GameState {
            val beside =
                city
                    .neighbors()
                    .filter { it != spot && isPlainLand(it) }
                    .sorted()
                    .first()
            return inCombat(
                cleared
                    .placed(attacker, spot)
                    .placed(second, beside)
                    .placed(defenders[0], city),
            )
        }

        fun isPlainLand(hex: HexCoord): Boolean {
            val found = context.map.hex(hex) ?: return false
            return found.isLand && !found.mountain && found.city == null && cleared.countersAt(hex).isEmpty()
        }

        fun inCombat(state: GameState): GameState =
            state.copy(position = base.position.copy(phase = StandardRuleset.COMBAT))

        fun odds(
            state: GameState,
            targets: List<HexCoord>,
            attackers: List<CounterId> = listOf(attacker),
        ): Double = preview(state, targets, attackers).odds.attackerWins

        /** Whether the AI with [profile] finds the attack of [attackers] on the city worth making. */
        fun worthAttacking(
            state: GameState,
            profile: AiProfile,
            attackers: List<CounterId> = listOf(attacker),
        ): Boolean {
            val assessment = Assessment(context, state, Side.AXIS, profile)
            val preview = preview(state, listOf(city), attackers)
            val value = assessment.judge.value(preview, assessment.attackCitiesValue(state, preview, listOf(city)))
            return assessment.judge.worthAttacking(preview, value)
        }

        fun preview(
            state: GameState,
            targets: List<HexCoord>,
            attackers: List<CounterId>,
        ): CombatPreview.Legal {
            val action = GameAction.DeclareCombat(Side.AXIS, targets, attackers)
            return assertIs<CombatPreview.Legal>(Combat.preview(context, state, action))
        }

        /** The attacks of the AI's combat phase that use the German counter of the scene. */
        fun attacksOn(
            state: GameState,
            profile: AiProfile,
        ): List<GameAction.DeclareCombat> =
            HeuristicAi(profile)
                .playPhase(context, state)
                .actions
                .filterIsInstance<GameAction.DeclareCombat>()
                .filter { attacker in it.attackers }
    }

    private companion object {
        const val CLEAR_RADIUS = 3
    }
}

package com.jesuslcorominas.mesademando.ui.tutorial

import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.ai.HeuristicAi
import com.jesuslcorominas.mesademando.core.combat.CombatEvent
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.board.AutoDeployment
import com.jesuslcorominas.mesademando.ui.newgame.AiDifficulty
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TutorialDefinitionTest {
    private val library by lazy { GameLibrary.of(TestData.documents()) }

    private val valid =
        TutorialDefinition(
            formatVersion = 1,
            setup = "francia-1940",
            side = "western_allies",
            ruleset = "europe-1939-advanced",
            difficulty = "hard",
            seed = 7,
        )

    private fun assertRejected(
        definition: TutorialDefinition,
        reason: String,
        against: GameLibrary = library,
    ) {
        val error = assertFailsWith<IllegalArgumentException> { definition.resolve(against) }
        assertContains(error.message.orEmpty(), reason)
    }

    @Test
    fun unreadableJsonIsRejected() {
        assertFailsWith<IllegalArgumentException> { TutorialDefinition.decode("{ not json") }
        assertFailsWith<IllegalArgumentException> { TutorialDefinition.decode("""{"formatVersion": 1}""") }
    }

    @Test
    fun unknownKeysAreIgnored() {
        val text =
            """{"formatVersion": 1, "setup": "s", "side": "axis", "ruleset": "r", "difficulty": "easy",
                "seed": 3, "later": true}"""

        assertEquals("s", TutorialDefinition.decode(text).setup)
    }

    @Test
    fun anotherFormatVersionIsRejected() = assertRejected(valid.copy(formatVersion = 2), "version")

    @Test
    fun aMissingScenarioIsRejected() = assertRejected(valid.copy(setup = "no-such-setup"), "no-such-setup")

    @Test
    fun anUnknownSideIsRejected() = assertRejected(valid.copy(side = "martians"), "martians")

    @Test
    fun aSideThatDoesNotPlayTheScenarioIsRejected() = assertRejected(valid.copy(side = "ussr"), "ussr")

    @Test
    fun aMissingRulesetIsRejected() = assertRejected(valid.copy(ruleset = "no-such-rules"), "no-such-rules")

    @Test
    fun aRulesetThatDoesNotFitTheScenarioIsRejected() {
        val scenario = library.setups.first { it.setup.id == valid.setup }
        val onlyClassic =
            GameLibrary(
                listOf(
                    PlayableSetup(
                        scenario.setup,
                        scenario.catalog,
                        scenario.map,
                        listOf(scenario.preset("europe-1939-classic")),
                    ),
                ),
            )

        assertRejected(valid, "europe-1939-advanced", onlyClassic)
    }

    @Test
    fun anUnknownDifficultyIsRejected() = assertRejected(valid.copy(difficulty = "brutal"), "brutal")

    @Test
    fun aValidDefinitionGivesTheSessionItDescribes() {
        val session = valid.resolve(library).session()

        assertEquals(setOf(Side.WESTERN_ALLIES), session.yourSides)
        assertEquals(
            session.sides.toSet() - Side.WESTERN_ALLIES,
            session.seats.seats
                .getValue(GameSession.AI),
        )
        assertEquals(listOf(GameSession.YOU), session.humanPlayers)
        assertEquals(AiDifficulty.HARD.profileId, session.aiProfileId)
        assertEquals(7L, session.initialState.seed)
        assertEquals("francia-1940", session.context.setup.id)
        assertEquals(
            library.setups
                .first { it.setup.id == "francia-1940" }
                .preset("europe-1939-advanced")
                .config,
            assertIs<StandardRuleset>(session.context.ruleset).config,
        )
    }

    @Test
    fun twoSessionsOfTheTutorialPlayTheSameGame() {
        val tutorial = TutorialDefinition.decode(TutorialFiles.real()).resolve(library)
        val first = tutorial.session()
        val second = tutorial.session()
        assertEquals(first.initialState, second.initialState)

        val person = ArrayList<List<GameAction>>()
        val firstGame = play(first) { state -> personPhase(first, state).also { person += it } }
        val replayed = person.iterator()
        val secondGame = play(second) { replayed.next() }

        assertTrue(firstGame.events.any { it is CombatEvent.CombatResolved }, "no dice were rolled")
        assertEquals(firstGame.events, secondGame.events)
        assertEquals(firstGame.state, secondGame.state)
    }

    private class Played(
        val state: GameState,
        val events: List<GameEvent>,
    )

    /** What the person does in a phase: the deployment is automatic, the rest is chosen once and then repeated. */
    private fun personPhase(
        session: GameSession,
        state: GameState,
    ): List<GameAction> =
        if (state.phase == StandardRuleset.DEPLOYMENT) {
            AutoDeployment.placeActive(session.context, state) + GameAction.EndPhase(state.activeSide)
        } else {
            HeuristicAi(AiProfiles.NORMAL).playPhase(session.context, state).actions
        }

    private fun play(
        session: GameSession,
        person: (GameState) -> List<GameAction>,
    ): Played {
        val engine = GameEngine(session.context)
        val ai = HeuristicAi(AiProfiles.byIdOrDefault(session.aiProfileId))
        val events = ArrayList<GameEvent>()
        var state = session.initialState
        repeat(PHASES) {
            if (state.isOver) return@repeat
            val actions =
                if (state.activeSide in session.yourSides) {
                    person(state)
                } else {
                    ai.playPhase(session.context, state).actions
                }
            for (action in actions) {
                val applied = assertIs<ActionResult.Applied>(engine.apply(state, action))
                state = applied.state
                events += applied.events
            }
        }
        return Played(state, events)
    }

    private companion object {
        /** Enough for the deployment and the first turns, where both sides already fight. */
        const val PHASES = 16
    }
}

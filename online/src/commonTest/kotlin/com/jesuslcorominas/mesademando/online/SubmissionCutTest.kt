package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.AutoPlacement
import com.jesuslcorominas.mesademando.core.game.EngineRejection
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.game.json.GameJson
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.online.TestWorld.ANA
import com.jesuslcorominas.mesademando.online.TestWorld.BEA
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SubmissionCutTest {
    private val game = TestWorld.started()

    private fun cut(
        from: GameState,
        actions: List<GameAction>,
        me: PlayerId = ANA,
        maxLength: Int = MAX_ACTIONS_LENGTH,
    ) = cutSubmissions(game, me, TestWorld.engine, from, actions, maxLength)

    private fun pieces(result: Cut): Cut.Pieces = assertIs<Cut.Pieces>(result)

    /** Every piece has to be legal as a submission, whatever the reason it was cut. */
    private fun assertLegal(
        script: Script,
        cut: Cut.Pieces,
        me: PlayerId,
    ) {
        val submissions =
            cut.pieces.mapIndexed { i, piece ->
                Submission(
                    number = script.submissions.size + 1 + i,
                    author = me,
                    kind = SubmissionKind.PLAY,
                    actions = GameJson.encodeActions(piece.actions),
                    next = piece.next,
                    key = TestWorld.key(i),
                )
            }
        val replay = assertIs<GameReplay.Legal>(replay(game, submissions, TestWorld.engine, script.state))
        assertEquals(cut.pieces.last().after, replay.state)
    }

    @Test
    fun `placements are kept until the phase closes`() {
        val script = Script(game)
        val placing = AutoPlacement.placeActive(TestWorld.engine.context, script.state)

        val open = pieces(cut(script.state, placing))
        val closed = pieces(cut(script.state, placing + script.endPhase()))

        assertTrue(placing.size >= 2)
        assertEquals(emptyList(), open.pieces)
        assertEquals(placing, open.draft)
        assertEquals(placing.fold(script.state, TestWorld::apply), open.state)
        assertEquals(listOf(placing + script.endPhase()), closed.pieces.map { it.actions })
        assertEquals(emptyList(), closed.draft)
        assertLegal(script, closed, ANA)
    }

    @Test
    fun `phases closed together go together and what follows them is a draft`() {
        val script = Script(game).apply { repeat(3) { playTurn() } }
        val end = script.endPhase()
        val phases = script.restOfTurn()

        val two = pieces(cut(script.state, listOf(end, end)))

        assertTrue(phases.size > 2, "$phases")
        assertEquals(listOf(listOf(end, end)), two.pieces.map { it.actions })
        assertEquals(Next.Same, two.pieces.single().next)
        assertLegal(script, two, ANA)
    }

    @Test
    fun `the change of side cuts even if the same player goes on`() {
        // Ana deploys; Bea deploys with her two sides, one after the other.
        val script = Script(game).apply { playTurn() }
        val first = script.restOfTurn()
        val between = first.fold(script.state, TestWorld::apply)
        val second =
            AutoPlacement.placeActive(TestWorld.engine.context, between) + GameAction.EndPhase(between.activeSide)

        val cut = pieces(cut(script.state, first + second, me = BEA))

        assertEquals(listOf(first, second), cut.pieces.map { it.actions })
        assertEquals(listOf<Next>(Next.Turn(BEA), Next.Turn(ANA)), cut.pieces.map { it.next })
        assertLegal(script, cut, BEA)
    }

    @Test
    fun `whatever throws dice ends a submission`() {
        // The axis plays last in turn 2, and closing it throws the initiative of turn 3.
        val script = Script(game)
        while (script.state.turn < 2 || script.state.activeSide != Side.AXIS) script.playTurn()
        val rest = script.restOfTurn()

        val cut = pieces(cut(script.state, rest))

        assertNotEquals(
            script.state.rng,
            cut.pieces
                .last()
                .after.rng,
        )
        assertEquals(rest, cut.pieces.flatMap { it.actions })
        assertLegal(script, cut, ANA)
    }

    @Test
    fun `a submission that is too long is split without closing the turn`() {
        val script = Script(game)
        val actions = script.restOfTurn()
        val whole = GameJson.encodeActions(actions).length

        val cut = pieces(cut(script.state, actions, maxLength = whole - 1))
        val exact = pieces(cut(script.state, actions, maxLength = whole))

        assertEquals(2, cut.pieces.size)
        assertEquals(Next.Same, cut.pieces.first().next)
        assertEquals(actions, cut.pieces.flatMap { it.actions })
        assertTrue(cut.pieces.all { GameJson.encodeActions(it.actions).length < whole })
        assertLegal(script, cut, ANA)
        assertEquals(1, exact.pieces.size)
    }

    @Test
    fun `what the engine refuses says which action and why`() {
        val script = Script(game)
        val placing = AutoPlacement.placeActive(TestWorld.engine.context, script.state)

        val refused = assertIs<Cut.Illegal>(cut(script.state, placing + placing.first()))
        val otherSide = assertIs<Cut.Illegal>(cut(script.state, listOf(GameAction.EndPhase(Side.USSR))))

        assertEquals(placing.size, refused.index)
        assertEquals(0, otherSide.index)
        assertIs<EngineRejection.NotActiveSide>(otherSide.reason)
    }

    @Test
    fun `nobody plays the turn of another player nor gives up their own`() {
        val script = Script(game)
        val mine = script.restOfTurn()
        val after = mine.fold(script.state, TestWorld::apply)

        val beyond = cut(script.state, mine + GameAction.EndPhase(after.activeSide))
        val lost = cut(script.state, listOf(GameAction.LoseTurn(script.state.activeSide)))

        assertEquals(Cut.Illegal(mine.size, null), beyond)
        assertEquals(Cut.Illegal(0, null), lost)
    }
}

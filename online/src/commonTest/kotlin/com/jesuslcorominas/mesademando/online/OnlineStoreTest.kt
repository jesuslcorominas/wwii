package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.SeedMix
import com.jesuslcorominas.mesademando.online.TestWorld.ANA
import com.jesuslcorominas.mesademando.online.TestWorld.BEA
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class OnlineStoreTest {
    private val store = InMemoryOnlineStore()
    private val id = OnlineGameId("game0000000000000001")
    private val key = "play.${id.value}"
    private val plays = LocalPlayStore(store, ANA, id)

    private val play: LocalPlay =
        Script(TestWorld.started()).let { script ->
            val first = script.playTurn()
            LocalPlay(
                after = 3,
                pending =
                    listOf(
                        first.copy(next = Next.Same),
                        first.copy(number = 2, next = Next.Turn(BEA)),
                        first.copy(number = 3, kind = SubmissionKind.LOST_TURN, next = Next.Over),
                    ),
                draft = script.restOfTurn(),
            )
        }

    @Test
    fun `what is saved comes back the same`() =
        runTest {
            assertEquals(SavedPlay.Nothing, plays.load())

            assertTrue(plays.save(play))

            assertEquals(SavedPlay.Found(play), plays.load())
        }

    @Test
    fun `saving nothing leaves nothing`() =
        runTest {
            plays.save(play)

            assertTrue(plays.save(LocalPlay(after = 3)))

            assertEquals(SavedPlay.Nothing, plays.load())
        }

    @Test
    fun `a damaged text or one of another format is unreadable`() =
        runTest {
            plays.save(play)
            val good = assertIs<StoredText.Found>(store.read(ANA, key)).text
            val bad =
                listOf(
                    "",
                    "{",
                    "[]",
                    "{}",
                    good.dropLast(5),
                    good.replace("\"formatVersion\":1", "\"formatVersion\":2"),
                    good.replace("lost_turn", "x").replace("LOST_TURN", "x"),
                    good.replaceAfter("\"draft\":", "\"nothing\"}"),
                )

            for (text in bad) {
                store.write(ANA, key, text)
                assertEquals(SavedPlay.Unreadable, plays.load(), text)
            }
        }

    @Test
    fun `each player has their own and deleting one leaves the rest`() =
        runTest {
            val other = LocalPlayStore(store, BEA, id)
            plays.save(play)

            assertEquals(SavedPlay.Nothing, other.load())
            other.save(LocalPlay(after = 1, draft = play.draft))
            store.clear(ANA)

            assertEquals(SavedPlay.Nothing, plays.load())
            assertEquals(SavedPlay.Found(LocalPlay(after = 1, draft = play.draft)), other.load())
        }

    @Test
    fun `the random digits are a half of a seed and never the same`() {
        val many = List(50) { secureHex() }

        assertTrue(many.all(SeedMix::isHalf))
        assertEquals(many.size, many.toSet().size)
        assertNotEquals(many[0].take(8), many[1].take(8))
    }
}

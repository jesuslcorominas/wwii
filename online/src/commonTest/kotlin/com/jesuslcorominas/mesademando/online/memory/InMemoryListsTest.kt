package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.online.OnlineGame
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.TestWorld.HALVES
import com.jesuslcorominas.mesademando.online.TestWorld.TWO
import com.jesuslcorominas.mesademando.online.memory.Table.Companion.HASH
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class InMemoryListsTest {
    private val table = Table()

    private suspend fun game(
        n: Int,
        ana: InMemoryClient,
        bea: InMemoryClient,
        abandon: Boolean,
    ) {
        val id = Table.gameId(n)
        ana.repository.create(id, TWO, "Ana", HASH)
        bea.repository.join(id, "Bea", HALVES[1])
        ana.repository.start(id, HALVES[0])
        if (abandon) assertEquals(DONE, bea.repository.abandon(id))
    }

    private fun ids(result: OnlineResult<List<OnlineGame>>): List<OnlineGame> =
        assertIs<OnlineResult.Success<List<OnlineGame>>>(result).value

    @Test
    fun openAndClosedGamesAreApartAndOnlyOnesOwn() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            val carlos = table.device("Carlos")
            game(1, ana, bea, abandon = true)
            table.now++
            game(2, ana, bea, abandon = false)
            table.now++
            ana.repository.create(Table.gameId(3), TWO, "Ana", HASH)

            assertEquals(listOf(3, 2).map(Table::gameId), ids(ana.repository.observeOpenGames().first()).map { it.id })
            assertEquals(listOf(Table.gameId(2)), ids(bea.repository.observeOpenGames().first()).map { it.id })
            assertEquals(listOf(Table.gameId(1)), ids(ana.repository.closedGames()).map { it.id })
            assertEquals(emptyList(), ids(carlos.repository.observeOpenGames().first()))
            assertEquals(emptyList(), ids(carlos.repository.closedGames()))
        }

    @Test
    fun closedGamesComeInPagesOfTwentyNewestFirst() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            // Every three end at the same time, so a page also breaks between equal dates.
            for (n in 1..45) {
                if (n % 3 == 1) table.now++
                game(n, ana, bea, abandon = true)
            }

            val pages = mutableListOf(ids(ana.repository.closedGames()))
            while (pages.last().isNotEmpty()) pages += ids(ana.repository.closedGames(pages.last().last()))

            assertEquals(listOf(20, 20, 5, 0), pages.map { it.size })
            val all = pages.flatten()
            assertEquals(45, all.map { it.id }.distinct().size)
            assertEquals(all.map { it.updatedAt }.sortedDescending(), all.map { it.updatedAt })
        }
}

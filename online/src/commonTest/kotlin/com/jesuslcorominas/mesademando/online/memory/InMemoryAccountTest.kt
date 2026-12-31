package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.online.AccountResult
import com.jesuslcorominas.mesademando.online.OnlineAccount
import com.jesuslcorominas.mesademando.online.OnlineResult
import com.jesuslcorominas.mesademando.online.TestWorld.HALVES
import com.jesuslcorominas.mesademando.online.TestWorld.TWO
import com.jesuslcorominas.mesademando.online.memory.Table.Companion.HASH
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class InMemoryAccountTest {
    private val table = Table()

    private val OnlineAccount.name get() = player.value?.name

    /** A device with a player that has Google. */
    private suspend fun google(
        token: String,
        name: String,
    ): InMemoryClient =
        table.server.client().also { assertEquals(AccountResult.Done, it.account.continueWithGoogle(token, name)) }

    @Test
    fun playingWithoutAnAccountMakesAPlayerWithItsProfile() =
        runTest {
            val ana = table.device("Ana")
            val other = table.device("Ana")

            val player = checkNotNull(ana.account.player.value)
            assertEquals("Ana", player.name)
            assertEquals(true, player.anonymous)
            assertNotEquals(ana.me, other.me)
            // With a session already open, it is the same player.
            assertEquals(AccountResult.Done, ana.account.playWithoutAccount("Other"))
            assertEquals(player, ana.account.player.value)
        }

    @Test
    fun aNameHasToBeValid() =
        runTest {
            val ana = table.device("Ana").account

            for (name in listOf("", "a".repeat(21), "a\nb")) {
                assertIs<AccountResult.Unexpected>(
                    table.server
                        .client()
                        .account
                        .playWithoutAccount(name),
                )
                assertIs<AccountResult.Unexpected>(
                    table.server
                        .client()
                        .account
                        .continueWithGoogle("g", name),
                )
                assertIs<AccountResult.Unexpected>(ana.rename(name))
            }
            assertEquals("Ana", ana.name)
        }

    @Test
    fun linkingGoogleKeepsThePlayer() =
        runTest {
            val ana = table.device("Ana")
            val id = ana.me

            assertEquals(AccountResult.Done, ana.account.continueWithGoogle("ana@g", null))

            assertEquals(id, ana.me)
            assertEquals(
                false,
                ana.account.player.value
                    ?.anonymous,
            )
            assertEquals(AccountResult.Done, ana.account.continueWithGoogle("ana@g", null))
            assertEquals(AccountResult.OtherAccount, ana.account.continueWithGoogle("other@g", null))
            // From another device it is the same player, with its name.
            val second = google("ana@g", "Ignored")
            assertEquals(id, second.me)
            assertEquals("Ana", second.account.name)
        }

    @Test
    fun aNewGooglePlayerNeedsAName() =
        runTest {
            val account = table.server.client().account

            assertEquals(AccountResult.NameNeeded, account.continueWithGoogle("ana@g", null))
            assertNull(account.name)
            assertEquals(AccountResult.Done, account.rename("Ana"))
            assertEquals("Ana", account.name)
            assertEquals("Ana", google("ana@g", "Other").account.name)
        }

    @Test
    fun aGoogleAccountWithAPlayerIsNotLinkedToAnother() =
        runTest {
            google("ana@g", "Ana")
            val guest = table.device("Guest")
            val before = guest.account.player.value

            assertEquals(AccountResult.AlreadyInUse, guest.account.continueWithGoogle("ana@g", null))

            assertEquals(before, guest.account.player.value)
        }

    @Test
    fun switchingForgetsTheAnonymousPlayer() =
        runTest {
            val ana = google("ana@g", "Ana")
            val guest = table.device("Guest")
            val old = guest.me
            table.started(guest, ana)
            assertEquals(AccountResult.OpenGames, guest.account.switchToGoogle("ana@g"))
            assertEquals(old, guest.me)
            guest.repository.abandon(table.id)

            assertEquals(AccountResult.Done, guest.account.switchToGoogle("ana@g"))

            assertEquals(ana.me, guest.me)
            assertEquals("Ana", guest.account.name)
            assertNull(table.game.names[old])
            assertEquals(setOf(ana.me), table.server.data.value.profiles.keys)
        }

    @Test
    fun aRoomCountsAsOpenToSwitch() =
        runTest {
            google("ana@g", "Ana")
            val guest = table.device("Guest")
            table.room(guest)
            val before = table.server.data.value

            assertEquals(AccountResult.OpenGames, guest.account.switchToGoogle("ana@g"))
            assertEquals(before, table.server.data.value)
        }

    @Test
    fun aSwitchThatFailsHalfwayNeverLeavesNobody() =
        runTest {
            for (step in SwitchStep.entries) {
                val table = Table()
                val ana = table.server.client().also { it.account.continueWithGoogle("ana@g", "Ana") }
                val guest = table.device("Guest")
                val old = guest.me
                table.started(guest, ana)
                guest.repository.abandon(table.id)
                guest.failSwitchAt(step)

                val result = guest.account.switchToGoogle("ana@g")

                val names = table.game.names[old]
                val profile = table.server.data.value.profiles[old]
                if (step == SwitchStep.DELETE_IDENTIFIER) {
                    assertEquals(AccountResult.IdentifierKept, result)
                    assertEquals(ana.me, guest.me)
                    assertNull(profile)
                } else {
                    assertEquals(AccountResult.NoConnection, result, "$step")
                    assertEquals(old, guest.me, "$step")
                    assertEquals("Guest", profile, "$step")
                    assertEquals(if (step == SwitchStep.FORGET_NAMES) "Ana" else null, names, "$step")
                    // Doing it again finishes it.
                    assertEquals(AccountResult.Done, guest.account.switchToGoogle("ana@g"), "$step")
                    assertEquals(ana.me, guest.me)
                }
            }
        }

    @Test
    fun onlyAnAnonymousPlayerSwitches() =
        runTest {
            google("bea@g", "Bea")
            val ana = google("ana@g", "Ana")

            assertIs<AccountResult.Unexpected>(ana.account.switchToGoogle("bea@g"))
            assertEquals("Ana", ana.account.name)
        }

    @Test
    fun renameLeavesTheNameOfTheGames() =
        runTest {
            val ana = table.device("Ana")
            table.room(ana)

            assertEquals(AccountResult.Done, ana.account.rename("Anita"))

            assertEquals("Anita", ana.account.name)
            assertEquals("Ana", table.game.names[ana.me])
        }

    @Test
    fun deletingAGooglePlayerMayNeedToConfirmWhoItIs() =
        runTest {
            val ana = google("ana@g", "Ana")
            val id = ana.me
            ana.confirmationExpired = true

            assertEquals(AccountResult.SignInAgain, ana.account.delete())
            assertEquals(id, ana.me)
            assertNull(ana.account.name)
            assertEquals(AccountResult.OtherAccount, ana.account.reauthenticate("other@g"))
            assertEquals(AccountResult.Done, ana.account.reauthenticate("ana@g"))
            assertEquals(AccountResult.Done, ana.account.delete())

            assertNull(ana.account.player.value)
            assertNotEquals(id, google("ana@g", "Ana").me)
        }

    @Test
    fun deletingAnAnonymousPlayerMayKeepItsIdentifier() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            bea.confirmationExpired = true

            assertEquals(AccountResult.Done, ana.account.delete())
            assertEquals(AccountResult.IdentifierKept, bea.account.delete())

            assertNull(ana.account.player.value)
            assertNull(bea.account.player.value)
            assertEquals(emptyMap(), table.server.data.value.profiles)
        }

    /** The order of docs/online.md, section 12, with the games left before the account. */
    @Test
    fun deletingAnAccountWithGames() =
        runTest {
            val ana = table.device("Ana")
            val bea = table.device("Bea")
            table.started(ana, bea)
            ana.repository.create(Table.gameId(2), TWO, "Ana", HASH)
            val id = ana.me

            assertEquals(DONE, ana.repository.closeRoom(Table.gameId(2)))
            assertEquals(DONE, ana.repository.abandon(table.id))
            assertEquals(DONE, ana.repository.forgetName(table.id))
            assertEquals(AccountResult.Done, ana.account.delete())

            assertEquals(id, table.game.left)
            assertEquals(mapOf(id to null, bea.me to "Guest"), table.game.names)
            assertEquals(OnlineResult.Success(listOf(table.game)), bea.repository.closedGames())
            assertEquals(HALVES[0], table.game.seeds[id])
        }

    @Test
    fun withoutConnectionOrQuotaNothingChanges() =
        runTest {
            val ana = table.device("Ana")
            val new = table.server.client()
            val before = table.server.data.value
            val operations: List<suspend () -> AccountResult> =
                listOf(
                    { new.account.playWithoutAccount("New") },
                    { new.account.continueWithGoogle("new@g", "New") },
                    { ana.account.switchToGoogle("ana@g") },
                    { ana.account.reauthenticate("ana@g") },
                    { ana.account.rename("Other") },
                    { ana.account.delete() },
                )

            ana.connected = false
            new.connected = false
            for (operation in operations) assertEquals(AccountResult.NoConnection, operation())
            ana.connected = true
            new.connected = true
            table.server.quotaExceeded = true
            for (operation in operations) assertEquals(AccountResult.QuotaExceeded, operation())

            assertEquals(before, table.server.data.value)
            assertNull(new.account.player.value)
            assertEquals("Ana", ana.account.name)
        }

    @Test
    fun withoutASessionThereIsNothingToChange() =
        runTest {
            val account = table.server.client().account

            assertIs<AccountResult.Unexpected>(account.rename("Ana"))
            assertIs<AccountResult.Unexpected>(account.delete())
            assertIs<AccountResult.Unexpected>(account.switchToGoogle("ana@g"))
            assertIs<AccountResult.Unexpected>(account.reauthenticate("ana@g"))
        }
}

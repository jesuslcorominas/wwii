package com.jesuslcorominas.mesademando.online.memory

import com.jesuslcorominas.mesademando.online.GameCode
import com.jesuslcorominas.mesademando.online.ONLINE_COMPAT
import com.jesuslcorominas.mesademando.online.OnlineAccount
import com.jesuslcorominas.mesademando.online.OnlineGameId
import com.jesuslcorominas.mesademando.online.OnlineGameRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/**
 * A server of online games that lives in memory, for the screens and the tests: no network and no SDK. It checks
 * the same as the security rules (docs/online.md, sections 2 to 5) in everything the interfaces let a client
 * write. What only an app that skips them could write (lying in `op`, touching other fields, editing a
 * submission) is left to the tests of the rules themselves.
 *
 * Each [client] is a device. Several share the server, also with the same player.
 *
 * @param clock the time of the server, in epoch milliseconds.
 * @param newCode makes the code of a room; if it is taken, it is asked for another one.
 */
class InMemoryOnline(
    internal val clock: () -> Long,
    internal val newCode: () -> GameCode = ::randomCode,
) {
    private val mutex = Mutex()
    private val stored = MutableStateFlow(ServerData())
    private val quota = MutableStateFlow(false)

    internal val data: StateFlow<ServerData> = stored.asStateFlow()
    internal val quotaState: StateFlow<Boolean> = quota.asStateFlow()

    /** `config/online`, or null as if the document were missing. */
    var requiredCompat: Int? = ONLINE_COMPAT

    /** While true, everything that reads or writes fails because the quota of the plan ran out. */
    var quotaExceeded: Boolean
        get() = quota.value
        set(value) {
            quota.value = value
        }

    /** A new device, connected and without a session. */
    fun client(): InMemoryClient = InMemoryClient(this)

    /** Runs [change] alone, as a transaction, and keeps the data it gives. */
    internal suspend fun <T> transact(change: (ServerData) -> Pair<ServerData, T>): T =
        mutex.withLock {
            val (after, result) = change(stored.value)
            stored.value = after
            result
        }
}

/** A device that uses [InMemoryOnline]: its session, its repository and what goes wrong in it. */
class InMemoryClient internal constructor(
    internal val server: InMemoryOnline,
) {
    private val memoryAccount = InMemoryAccount(this)
    private val cache = MutableStateFlow<ServerData?>(null)
    private val seen = MutableStateFlow(emptySet<OnlineGameId>())
    private var loseNext = false

    /** What this device last had from the server, or null while it is connected. */
    internal val cached: StateFlow<ServerData?> = cache.asStateFlow()

    val account: OnlineAccount = memoryAccount
    val repository: OnlineGameRepository = InMemoryRepository(this)

    /**
     * Without connection, what is observed goes on with the last data and `fromCache`, and the rest fails with
     * `NoConnection` without changing anything.
     */
    var connected: Boolean
        get() = cache.value == null
        set(value) {
            if (value != connected) cache.value = if (value) null else server.data.value
        }

    /** The next operation of the repository that writes gets in, but this device is told `NoConnection`. */
    fun loseNextResponse() {
        loseNext = true
    }

    /** Makes the next `switchToGoogle` fail at [step], once. */
    fun failSwitchAt(step: SwitchStep) {
        memoryAccount.failure = step
    }

    /** While true, the identifier cannot be deleted without confirming again who the player is. */
    var confirmationExpired: Boolean by memoryAccount::confirmationExpired

    internal fun takeLostResponse(): Boolean = loseNext.also { loseNext = false }

    internal fun remember(ids: Collection<OnlineGameId>) = seen.update { it + ids }

    internal fun hasSeen(id: OnlineGameId): Boolean = id in seen.value
}

/** Steps of `switchToGoogle` that can fail after its first check (docs/online.md, section 12). */
enum class SwitchStep { FORGET_NAMES, DELETE_PROFILE, SIGN_IN, DELETE_IDENTIFIER }

private const val CODE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
private const val CODE_LENGTH = 8

private fun randomCode() = GameCode(List(CODE_LENGTH) { CODE_LETTERS.random(Random) }.joinToString(""))

package com.jesuslcorominas.mesademando.services

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class LocalRemoteConfigTest {
    private val flag = BooleanKey("flag", true)
    private val count = LongKey("count", 3)
    private val ratio = DoubleKey("ratio", 0.5)
    private val label = StringKey("label", "default")

    @Test
    fun givesTheDefaultOfEveryKeyWithoutValues() {
        val config = LocalRemoteConfig()

        assertEquals(true, config[flag])
        assertEquals(3L, config[count])
        assertEquals(0.5, config[ratio])
        assertEquals("default", config[label])
    }

    @Test
    fun givesTheValueSetForTheKey() {
        val config = LocalRemoteConfig(mapOf("flag" to false, "count" to 7L, "ratio" to 1.5, "label" to "set"))

        assertEquals(false, config[flag])
        assertEquals(7L, config[count])
        assertEquals(1.5, config[ratio])
        assertEquals("set", config[label])
    }

    @Test
    fun givesTheDefaultWhenTheValueHasAnotherType() {
        val config = LocalRemoteConfig(mapOf("count" to "seven", "flag" to 1L))

        assertEquals(3L, config[count])
        assertEquals(true, config[flag])
    }

    @Test
    fun fetchingChangesNothing() {
        val config = LocalRemoteConfig(mapOf("count" to 7L))

        assertFalse(runSuspend { config.fetchAndActivate() })
        assertEquals(7L, config[count])
    }
}

/** Runs [block], which must not suspend: the local configuration never does. */
private fun <T> runSuspend(block: suspend () -> T): T {
    var result: Result<T>? = null
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
    return checkNotNull(result) { "The block suspended" }.getOrThrow()
}

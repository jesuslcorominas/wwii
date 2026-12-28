package com.jesuslcorominas.mesademando.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OnSceneTest {
    @Test
    fun aFailureOnTheSceneReachesTheTest() {
        val failure = assertFailsWith<AssertionError> { scene { throw AssertionError("on the scene") } }

        assertEquals("on the scene", failure.message)
    }

    @Test
    fun aSceneInsideAnotherFailsInsteadOfHanging() {
        assertFailsWith<IllegalStateException> { scene { scene {} } }
    }

    private fun scene(body: () -> Unit) = onScene(100, 100, content = {}) { body() }
}

package com.jesuslcorominas.mesademando.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.use
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackDispatcherTest {
    @Test
    fun withNoInterceptorBackGoesToTheNavigator() {
        assertFalse(BackDispatcher().dispatch())
    }

    @Test
    fun whatIsInsideTakesBackFirstAndTheScreenAfter() {
        val dispatcher = BackDispatcher()
        val calls = mutableListOf<String>()
        var selected by mutableStateOf(true)
        var shown by mutableStateOf(true)
        ImageComposeScene(100, 100) {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                if (shown) {
                    // As the game screen: its interceptor first, then its content.
                    BackInterceptor { calls += "menu" }
                    Box { BackInterceptor(enabled = selected) { calls += "selection" } }
                }
            }
        }.use { scene ->
            scene.render()
            assertTrue(dispatcher.intercepts)
            assertTrue(dispatcher.dispatch())

            selected = false
            scene.render()
            assertTrue(dispatcher.dispatch())

            shown = false
            scene.render()
            assertFalse(dispatcher.intercepts)
            assertFalse(dispatcher.dispatch())
        }
        assertEquals(listOf("selection", "menu"), calls)
    }

    @Test
    fun withTheMenuOpenBackClosesItBeforeDroppingTheSelection() {
        val dispatcher = BackDispatcher()
        var menuOpen by mutableStateOf(true)
        var dropped = 0
        ImageComposeScene(100, 100) {
            CompositionLocalProvider(LocalBackDispatcher provides dispatcher) {
                // As the game screen: the board lets «back» through while the menu is open.
                BackInterceptor { menuOpen = !menuOpen }
                Box { BackInterceptor(enabled = !menuOpen) { dropped++ } }
            }
        }.use { scene ->
            scene.render()
            assertTrue(dispatcher.dispatch())
            assertFalse(menuOpen)
            assertEquals(0, dropped)

            scene.render()
            assertTrue(dispatcher.dispatch())
            assertEquals(1, dropped)
        }
    }

    @Test
    fun escapeGoesBackOnceOnReleaseAndTakesThePressSoTheWindowDoesNotGoBackAgain() {
        var backs = 0
        val goBack = {
            backs++
            true
        }
        assertTrue(escapeAsBack(Key.Escape, KeyEventType.KeyDown, canGoBack = true, goBack))
        assertEquals(0, backs)
        assertTrue(escapeAsBack(Key.Escape, KeyEventType.KeyUp, canGoBack = true, goBack))
        assertEquals(1, backs)

        // With nowhere to go back to, the press is left to the window.
        assertFalse(escapeAsBack(Key.Escape, KeyEventType.KeyDown, canGoBack = false, goBack))
        assertFalse(escapeAsBack(Key.Enter, KeyEventType.KeyUp, canGoBack = true, goBack))
        assertEquals(1, backs)
    }
}

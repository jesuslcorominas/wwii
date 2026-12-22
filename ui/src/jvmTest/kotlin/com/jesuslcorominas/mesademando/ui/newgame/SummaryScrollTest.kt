package com.jesuslcorominas.mesademando.ui.newgame

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.use
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SummaryScrollTest {
    @Test
    fun choosingAnotherSetupScrollsTheSummaryBackToTheTop() {
        var setupId by mutableStateOf("france")
        var scroll: ScrollState? = null
        ImageComposeScene(100, 100) {
            scroll = rememberSummaryScroll(setupId)
        }.use { scene ->
            scene.render(0)
            val first = scroll!!
            runBlocking { first.scrollTo(40) }
            scene.render(FRAME_NANOS)
            assertSame(first, scroll, "the same setup keeps its scroll")
            assertEquals(40, scroll!!.value)

            setupId = "barbarossa"
            scene.render(2 * FRAME_NANOS)
            assertEquals(0, scroll!!.value)
        }
    }

    private companion object {
        const val FRAME_NANOS = 16_000_000L
    }
}

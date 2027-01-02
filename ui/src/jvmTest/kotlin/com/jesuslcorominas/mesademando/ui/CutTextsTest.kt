package com.jesuslcorominas.mesademando.ui

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/** [cutTexts] finds a text cut in any way, and only those. */
class CutTextsTest {
    @Test
    fun aTextWithMoreLinesThanItMayShowIsCut() {
        assertEquals(listOf(PHRASE), cut { Text(PHRASE, narrow, maxLines = 1, overflow = TextOverflow.Clip) })
    }

    @Test
    fun aTextThatEndsInAnEllipsisIsCut() {
        assertEquals(listOf(PHRASE), cut { Text(PHRASE, narrow, maxLines = 1, overflow = TextOverflow.Ellipsis) })
    }

    /** With its styles, as the layout of a plain text is read as if it could always go on in the next line. */
    @Test
    fun aLineWiderThanItsRoomIsCut() {
        assertEquals(listOf(PHRASE), cut { Text(AnnotatedString(PHRASE), narrow, softWrap = false) })
    }

    @Test
    fun aTextThatFitsIsNotCut() {
        assertEquals(emptyList(), cut { Text(PHRASE) })
        assertEquals(emptyList(), cut { Text(PHRASE, narrow) }, "in several lines")
    }

    private fun cut(content: @Composable () -> Unit): List<String> =
        composed(AppLanguage.SPANISH, content = content) { it.cutTexts() }

    private companion object {
        const val PHRASE = "Una frase bastante larga"

        /** Room for a word of [PHRASE], not for all of it. */
        val narrow = Modifier.width(80.dp)
    }
}

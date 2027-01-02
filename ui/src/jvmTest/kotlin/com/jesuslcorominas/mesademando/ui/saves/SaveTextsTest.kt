package com.jesuslcorominas.mesademando.ui.saves

import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Why a game cannot be loaded, as players read it: what happened, without the inner workings of the game. */
class SaveTextsTest {
    private val spanish =
        mapOf(
            SaveProblem.StorageFailed to "No se ha podido leer el almacenamiento del dispositivo.",
            SaveProblem.StorageFull to "El almacenamiento del dispositivo está lleno.",
            SaveProblem.Missing to "La partida ya no está guardada.",
            SaveProblem.UnreadableHeader to "Los datos de la partida están dañados.",
            SaveProblem.MalformedGame to "Los datos de la partida están dañados.",
            SaveProblem.UnsupportedVersion(10) to
                "La partida se guardó con otra versión del juego y esta no puede abrirla.",
            SaveProblem.UnknownSetup("gone") to "La campaña de esta partida no está en esta versión del juego.",
            SaveProblem.InvalidContext to
                "La partida no es compatible con esta versión del juego. Puedes empezar una nueva.",
            SaveProblem.ReplayRejected(72) to
                "Esta versión del juego no puede recuperar la partida. Puedes empezar una nueva.",
        )
    private val english =
        mapOf(
            SaveProblem.StorageFailed to "The storage of the device could not be read.",
            SaveProblem.StorageFull to "The storage of the device is full.",
            SaveProblem.Missing to "The game is no longer saved.",
            SaveProblem.UnreadableHeader to "The data of the game are damaged.",
            SaveProblem.MalformedGame to "The data of the game are damaged.",
            SaveProblem.UnsupportedVersion(10) to
                "The game was saved with another version of the app, and this one cannot open it.",
            SaveProblem.UnknownSetup("gone") to "The campaign of this game is not in this version of the game.",
            SaveProblem.InvalidContext to
                "The game is not compatible with this version of the app. You can start a new one.",
            SaveProblem.ReplayRejected(72) to
                "This version of the app cannot recover the game. You can start a new one.",
        )

    @AfterTest
    fun restoreLanguage() {
        applyAppLocale(AppLanguage.SPANISH.effectiveCode(""))
    }

    @Test
    fun everyProblemHasItsTextInSpanish() {
        assertEquals(spanish, textsIn(AppLanguage.SPANISH, spanish.keys))
    }

    @Test
    fun everyProblemHasItsTextInEnglish() {
        assertEquals(english, textsIn(AppLanguage.ENGLISH, english.keys))
    }

    @Test
    fun noTextNamesTheInnerWorkings() {
        val texts =
            textsIn(AppLanguage.SPANISH, spanish.keys).values + textsIn(AppLanguage.ENGLISH, english.keys).values

        for (text in texts) {
            assertTrue(text.none { it.isDigit() }, text)
            assertTrue(INNER_TERMS.none { it in text.lowercase() }, text)
        }
    }

    private fun textsIn(
        language: AppLanguage,
        problems: Set<SaveProblem>,
    ): Map<SaveProblem, String> {
        var texts = emptyMap<SaveProblem, String>()
        composed(language, content = { texts = problems.associateWith { problemText(it) } }) {}
        return texts
    }

    private companion object {
        val INNER_TERMS = listOf("motor", "engine", "acción", "action", "formato", "format", "replay")
    }
}

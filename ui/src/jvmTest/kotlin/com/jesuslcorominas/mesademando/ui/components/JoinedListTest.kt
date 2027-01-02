package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.material3.Text
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JoinedListTest {
    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun joined(
        vararg items: String,
        language: AppLanguage = AppLanguage.SPANISH,
    ): String = composed(language, content = { Text(joinedList(items.toList())) }) { it.labels().single() }

    @Test
    fun spanishChangesTheLastWordBeforeTheSoundI() {
        assertEquals("Alemania, Hungría y Rumanía", joined("Alemania", "Hungría", "Rumanía"))
        assertEquals("Alemania e Italia", joined("Alemania", "Italia"))
        assertEquals("aguja e hilo", joined("aguja", "hilo"))
        // The sound is not «i» here.
        assertEquals("agua y hielo", joined("agua", "hielo"))
    }

    @Test
    fun englishDoesNot() {
        assertEquals("Alemania and Italia", joined("Alemania", "Italia", language = AppLanguage.ENGLISH))
    }
}

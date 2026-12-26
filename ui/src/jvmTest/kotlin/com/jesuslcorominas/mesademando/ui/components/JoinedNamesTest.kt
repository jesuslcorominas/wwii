package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.material3.Text
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Names of the data inside a sentence, with the article the language gives to some of them. */
class JoinedNamesTest {
    @AfterTest
    fun restoreLanguage() = applyAppLocale("es")

    private fun joined(
        names: List<String>,
        language: AppLanguage = AppLanguage.SPANISH,
    ) = composed(language, content = { Text(joinedNames(names)) }) { it.labels().single() }

    @Test
    fun onlyTheNamesThatTakeAnArticleHaveIt() {
        val soviet = "Unión Soviética"
        assertEquals("la $soviet", joined(listOf(soviet)))
        assertEquals("Francia y la $soviet", joined(listOf("Francia", soviet)))
        assertEquals("Francia and $soviet", joined(listOf("Francia", soviet), AppLanguage.ENGLISH))
    }

    @Test
    fun theOtherNationsStayAsTheyAre() {
        val nations =
            GameLibrary
                .of(TestData.documents())
                .setups
                .first()
                .catalog.nations
                .map { it.name }
        assertEquals(listOf("Unión Soviética"), nations.filter { joined(listOf(it)) != it })
    }
}

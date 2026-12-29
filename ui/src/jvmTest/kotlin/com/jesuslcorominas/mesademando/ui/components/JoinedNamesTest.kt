package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.material3.Text
import com.jesuslcorominas.mesademando.ui.TestData
import com.jesuslcorominas.mesademando.ui.composed
import com.jesuslcorominas.mesademando.ui.labels
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.names_with_article
import com.jesuslcorominas.mesademando.ui.settings.AppLanguage
import com.jesuslcorominas.mesademando.ui.settings.applyAppLocale
import com.jesuslcorominas.mesademando.ui.settings.effectiveCode
import org.jetbrains.compose.resources.stringResource
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    /** The list with the articles is apart from the names: a name that changes there has to change here too. */
    @Test
    fun everyNameWithAnArticleIsOneOfTheDataInItsLanguage() {
        for (language in listOf(AppLanguage.SPANISH, AppLanguage.ENGLISH)) {
            val setups = TestData.library().inLanguage(language.effectiveCode("")).setups
            val names =
                setups.flatMap { setup ->
                    setup.catalog.nations.map { it.name } + setup.map.territories.map { it.name }
                }
            val listed =
                composed(language, content = { Text(stringResource(Res.string.names_with_article)) }) {
                    it.labels().single().split('|')
                }

            assertTrue(listed.isNotEmpty())
            for (name in listed) assertTrue(name.substringAfter(' ') in names, "${language.code}: $name")
        }
    }

    @Test
    fun theEnglishNamesTakeTheirArticle() {
        val names = listOf("France", "Netherlands", "Soviet Union")

        assertEquals("France, the Netherlands and the Soviet Union", joined(names, AppLanguage.ENGLISH))
    }
}

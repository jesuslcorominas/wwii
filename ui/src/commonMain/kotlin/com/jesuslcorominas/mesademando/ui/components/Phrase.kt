package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.runtime.Composable
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.nation.Side
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A sentence worked out from the game before knowing the language: its [text] and what fills it. The
 * placeholders of the text go in this order: the [sides] as one list, the [of] sides as another («del Eje»),
 * the [names], the [term] and the [numbers]; what a sentence does not have takes no placeholder.
 */
internal data class Phrase(
    val text: PhraseText,
    val sides: List<Side> = emptyList(),
    val of: List<Side> = emptyList(),
    val names: List<String> = emptyList(),
    val term: StringResource? = null,
    val numbers: List<Int> = emptyList(),
) {
    constructor(
        text: StringResource,
        sides: List<Side> = emptyList(),
        of: List<Side> = emptyList(),
        names: List<String> = emptyList(),
        term: StringResource? = null,
        numbers: List<Int> = emptyList(),
    ) : this(PhraseText.Plain(text), sides, of, names, term, numbers)
}

internal sealed interface PhraseText {
    data class Plain(
        val text: StringResource,
    ) : PhraseText

    /** A sentence whose words change with [quantity], one of its numbers. */
    data class Counted(
        val text: PluralStringResource,
        val quantity: Int,
    ) : PhraseText
}

@Composable
internal fun phraseText(phrase: Phrase): String {
    val args = mutableListOf<Any>()
    if (phrase.sides.isNotEmpty()) args += sideNames(phrase.sides)
    if (phrase.of.isNotEmpty()) args += ofSides(phrase.of)
    if (phrase.names.isNotEmpty()) args += joinedNames(phrase.names)
    phrase.term?.let { args += stringResource(it) }
    args.addAll(phrase.numbers)
    return when (val text = phrase.text) {
        is PhraseText.Plain -> stringResource(text.text, *args.toTypedArray())
        is PhraseText.Counted -> pluralStringResource(text.text, text.quantity, *args.toTypedArray())
    }
}

/** Name of the city [id] as the map gives it. */
internal fun HexMap.cityName(id: CityId): String =
    cityHex(id)
        ?.let(::hex)
        ?.city
        ?.name ?: id.value

/** Letters with marks that names of the maps use, by the plain letter they go with in a list. */
private val PLAIN_LETTERS: Map<Char, Char> =
    listOf(
        'a' to "áàâäãåă",
        'c' to "çćč",
        'e' to "éèêëę",
        'i' to "íìîïı",
        'l' to "ł",
        'n' to "ń",
        'o' to "óòôöõøő",
        's' to "šśș",
        't' to "ț",
        'u' to "úùûüű",
        'z' to "źžż",
    ).flatMap { (plain, marked) -> marked.map { it to plain } }.toMap()

/**
 * What a name is sorted by in the lists: without marks, so «Ámsterdam» goes with the A. The «ñ» is a letter of
 * its own, after the «n».
 */
internal fun sortKey(name: String): String =
    name
        .lowercase()
        .map { PLAIN_LETTERS[it] ?: it }
        .joinToString("")
        .replace("ñ", "n~")

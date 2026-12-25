package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.runtime.Composable
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexMap
import com.jesuslcorominas.mesademando.core.nation.Side
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A sentence worked out from the game before knowing the language: its [text] and what fills it. The
 * placeholders of the text go in this order: the [sides] as one list, the [names] as another, the [term] and
 * the [numbers]; what a sentence does not have takes no placeholder.
 */
internal data class Phrase(
    val text: StringResource,
    val sides: List<Side> = emptyList(),
    val names: List<String> = emptyList(),
    val term: StringResource? = null,
    val numbers: List<Int> = emptyList(),
)

@Composable
internal fun phraseText(phrase: Phrase): String {
    val args = mutableListOf<Any>()
    if (phrase.sides.isNotEmpty()) args += sideNames(phrase.sides)
    if (phrase.names.isNotEmpty()) args += joinedList(phrase.names)
    phrase.term?.let { args += stringResource(it) }
    args.addAll(phrase.numbers)
    return stringResource(phrase.text, *args.toTypedArray())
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

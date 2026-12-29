package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RuleBlock
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.core.setup.TurnPeriod
import com.jesuslcorominas.mesademando.ui.game.hud.periodText
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.block_city_capture
import com.jesuslcorominas.mesademando.ui.resources.block_city_victory
import com.jesuslcorominas.mesademando.ui.resources.block_combat
import com.jesuslcorominas.mesademando.ui.resources.block_mountain
import com.jesuslcorominas.mesademando.ui.resources.block_pass_over
import com.jesuslcorominas.mesademando.ui.resources.block_special_reinforcements
import com.jesuslcorominas.mesademando.ui.resources.block_transport
import com.jesuslcorominas.mesademando.ui.resources.block_turn_order
import com.jesuslcorominas.mesademando.ui.resources.block_war_entry
import com.jesuslcorominas.mesademando.ui.resources.list_last_separator
import com.jesuslcorominas.mesademando.ui.resources.list_last_separator_before_i
import com.jesuslcorominas.mesademando.ui.resources.list_separator
import com.jesuslcorominas.mesademando.ui.resources.names_with_article
import com.jesuslcorominas.mesademando.ui.resources.turns
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** «A, B y C» in the language of the interface. */
@Composable
internal fun joinedList(items: List<String>): String {
    if (items.size <= 1) return items.firstOrNull().orEmpty()
    val separator = stringResource(Res.string.list_separator)
    val last =
        stringResource(
            if (startsWithI(items.last())) Res.string.list_last_separator_before_i else Res.string.list_last_separator,
        )
    return items.dropLast(1).joinToString(separator) + last + items.last()
}

/** [names] of the data joined as a list inside a sentence: «Reino Unido, Francia y la Unión Soviética». */
@Composable
internal fun joinedNames(names: List<String>): String {
    val withArticle = stringResource(Res.string.names_with_article).split('|').associateBy { it.substringAfter(' ') }
    return joinedList(names.map { withArticle[it] ?: it })
}

/** Whether [name] starts with the sound «i»: «Italia» or «Hilo», but not «Hielo». */
private fun startsWithI(name: String): Boolean =
    Regex("^h?[ií](?![aeou])", RegexOption.IGNORE_CASE).containsMatchIn(name)

/** Names of [sides] joined as a list. */
@Composable
internal fun sideNames(sides: Collection<Side>): String = joinedList(sides.map { sideName(it) })

/** [sides] as the owners of something: «del Eje», «de los Aliados occidentales y de la URSS». */
@Composable
internal fun ofSides(sides: Collection<Side>): String =
    joinedList(sides.map { stringResource(SidePresentation.nameOf(it)) })

/** Name of a block of rules, the unit of the loose options. */
internal fun RuleBlock.label(): StringResource =
    when (this) {
        RuleBlock.COMBAT -> Res.string.block_combat
        RuleBlock.MOUNTAIN -> Res.string.block_mountain
        RuleBlock.PASS_OVER -> Res.string.block_pass_over
        RuleBlock.TRANSPORT -> Res.string.block_transport
        RuleBlock.TURN_ORDER -> Res.string.block_turn_order
        RuleBlock.CITY_CAPTURE -> Res.string.block_city_capture
        RuleBlock.CITY_VICTORY -> Res.string.block_city_victory
        RuleBlock.SPECIAL_REINFORCEMENTS -> Res.string.block_special_reinforcements
        RuleBlock.WAR_ENTRY -> Res.string.block_war_entry
    }

/** «18 turnos · sep 1939 – ago 1945»: length and period of a campaign or scenario, from its data. */
@Composable
internal fun setupFacts(setup: GameSetup): String {
    val turns = pluralStringResource(Res.plurals.turns, setup.turnCount, setup.turnCount)
    val calendar = setup.calendar ?: return turns
    val period = TurnPeriod(calendar.periodOf(setup.firstTurn).first, calendar.periodOf(setup.lastTurn).last)
    return "$turns · ${periodText(period, capitalized = false)}"
}

/** [text] in [style], smaller only when its widest word would not fit across and would break in two. */
@Composable
internal fun WholeWordsText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val room = constraints.maxWidth
        val fitted =
            remember(text, style, density, room, measurer) {
                val widest = text.split(' ').maxOf { measurer.measure(it, style, softWrap = false).size.width }
                // With no room at all there is no size that fits, and a text of size zero cannot be laid out.
                if (widest <= room || room == 0) {
                    style
                } else {
                    // In pixels, as the system may not scale every size of text alike.
                    style.copy(fontSize = with(density) { (style.fontSize.toPx() * room / widest * ROUNDING).toSp() })
                }
            }
        Text(text, style = fitted, color = color)
    }
}

/** What a word can grow when its size is rounded. */
private const val ROUNDING = 0.99f

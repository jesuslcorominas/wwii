package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.BattleKind
import com.jesuslcorominas.mesademando.core.combat.CombatRejection
import com.jesuslcorominas.mesademando.core.combat.CombatWinner
import com.jesuslcorominas.mesademando.core.combat.Fighter
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyRejection
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.ui.board.BoardStyle
import com.jesuslcorominas.mesademando.ui.components.WholeWordsText
import com.jesuslcorominas.mesademando.ui.game.hud.nationName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_advance
import com.jesuslcorominas.mesademando.ui.resources.combat_advance_change
import com.jesuslcorominas.mesademando.ui.resources.combat_advance_text
import com.jesuslcorominas.mesademando.ui.resources.combat_attacker_wins
import com.jesuslcorominas.mesademando.ui.resources.combat_attackers
import com.jesuslcorominas.mesademando.ui.resources.combat_cancel
import com.jesuslcorominas.mesademando.ui.resources.combat_casualty_rolls
import com.jesuslcorominas.mesademando.ui.resources.combat_combined
import com.jesuslcorominas.mesademando.ui.resources.combat_continue
import com.jesuslcorominas.mesademando.ui.resources.combat_decimal
import com.jesuslcorominas.mesademando.ui.resources.combat_defender_wins
import com.jesuslcorominas.mesademando.ui.resources.combat_defenders
import com.jesuslcorominas.mesademando.ui.resources.combat_eliminated_enemy
import com.jesuslcorominas.mesademando.ui.resources.combat_eliminated_own
import com.jesuslcorominas.mesademando.ui.resources.combat_expected
import com.jesuslcorominas.mesademando.ui.resources.combat_face
import com.jesuslcorominas.mesademando.ui.resources.combat_fighter
import com.jesuslcorominas.mesademando.ui.resources.combat_fighter_bonus
import com.jesuslcorominas.mesademando.ui.resources.combat_hint_declaring
import com.jesuslcorominas.mesademando.ui.resources.combat_hint_idle
import com.jesuslcorominas.mesademando.ui.resources.combat_lose
import com.jesuslcorominas.mesademando.ui.resources.combat_no_advance
import com.jesuslcorominas.mesademando.ui.resources.combat_no_effect
import com.jesuslcorominas.mesademando.ui.resources.combat_no_losses
import com.jesuslcorominas.mesademando.ui.resources.combat_obligations
import com.jesuslcorominas.mesademando.ui.resources.combat_percent
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_already_fought
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_cannot_be_attacked
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_empty_target
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_mixed_sides
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_mixed_types
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_mountain
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_no_attacker_next
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_not_adjacent
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_not_at_war
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_not_enemy
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_obligation
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_other
import com.jesuslcorominas.mesademando.ui.resources.combat_reject_too_many
import com.jesuslcorominas.mesademando.ui.resources.combat_retreated_enemy
import com.jesuslcorominas.mesademando.ui.resources.combat_retreated_own
import com.jesuslcorominas.mesademando.ui.resources.combat_roll
import com.jesuslcorominas.mesademando.ui.resources.combat_rolling
import com.jesuslcorominas.mesademando.ui.resources.combat_round
import com.jesuslcorominas.mesademando.ui.resources.combat_stand_eliminated
import com.jesuslcorominas.mesademando.ui.resources.combat_stand_failed
import com.jesuslcorominas.mesademando.ui.resources.combat_stand_held
import com.jesuslcorominas.mesademando.ui.resources.combat_stand_retreated
import com.jesuslcorominas.mesademando.ui.resources.combat_tie
import com.jesuslcorominas.mesademando.ui.resources.combat_tie_reroll
import com.jesuslcorominas.mesademando.ui.resources.combat_title
import com.jesuslcorominas.mesademando.ui.resources.combat_title_declare
import com.jesuslcorominas.mesademando.ui.resources.combat_win
import com.jesuslcorominas.mesademando.ui.resources.combat_win_probability
import com.jesuslcorominas.mesademando.ui.resources.rb_help_see_rule
import com.jesuslcorominas.mesademando.ui.rulebook.ChapterId
import com.jesuslcorominas.mesademando.ui.rulebook.LocalOpenRule
import com.jesuslcorominas.mesademando.ui.rulebook.RuleHelp
import com.jesuslcorominas.mesademando.ui.rulebook.RuleHelpLine
import com.jesuslcorominas.mesademando.ui.rulebook.modifierText
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The controls of the combat phase (mocks «DeclararCombate» and «Combate»), in the body of the HUD panel
 * like the movement panel: the pending obligations, the combat being put together with the engine's odds,
 * the dice rolling for [animation], the result and the advance. The declaration is laid out across
 * (attackers and defenders side by side), below the odds, so that the chance of victory shows with no scroll
 * in a phone in portrait, whoever fights. Buttons of 44 dp at least, the main action last and under the thumb.
 */
@Composable
fun CombatPanel(
    context: GameContext,
    style: BoardStyle,
    model: CombatPanelModel,
    animation: AnimationLevel,
    onObligation: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    onRolled: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = style.floatingContent
    Column(
        modifier
            .background(style.floatingSurface.copy(alpha = 1f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(COMBAT_GAP.dp),
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(COMBAT_GAP.dp),
        ) {
            val stage = model.stage
            val title =
                if (stage is CombatPanelModel.Stage.Idle || stage is CombatPanelModel.Stage.Declaring) {
                    Res.string.combat_title_declare
                } else {
                    Res.string.combat_title
                }
            Text(stringResource(title), color = content, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            when (stage) {
                CombatPanelModel.Stage.Idle -> CombatPrompt(style, model, onObligation)
                is CombatPanelModel.Stage.Declaring -> Declaring(context, stage, content)
                is CombatPanelModel.Stage.Rolling ->
                    RollingDice(diceLevel(animation), onRolled, stage.outcome.rounds.size) { progress ->
                        Rolling(context, stage, progress, content)
                    }
                is CombatPanelModel.Stage.Played -> Played(context, stage.outcome, content)
                is CombatPanelModel.Stage.Advancing -> {
                    Text(
                        stringResource(Res.string.combat_advance_text, counterName(context, stage.counter)),
                        color = content,
                        fontSize = 15.sp,
                    )
                    if (stage.others > 0) CombatHint(Res.string.combat_advance_change, content)
                }
            }
        }
        Buttons(model.stage, onCancel, onConfirm, onContinue)
    }
}

/**
 * The combat phase with no combat selected: the pending obligations by zone of control (a tap proposes
 * their combat) and how to start one. Over the idle content of the HUD panel, or in the combat panel.
 */
@Composable
fun CombatPrompt(
    style: BoardStyle,
    model: CombatPanelModel,
    onObligation: () -> Unit,
) {
    Column {
        if (model.obligations > 0) {
            Text(
                stringResource(Res.string.combat_obligations, model.obligations),
                color = AppColors["warning"],
                fontSize = 15.sp,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable(role = Role.Button, onClick = onObligation)
                        .padding(vertical = 12.dp),
            )
        }
        CombatHint(Res.string.combat_hint_idle, style.floatingContent)
    }
}

@Composable
private fun Buttons(
    stage: CombatPanelModel.Stage,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    onContinue: () -> Unit,
) {
    val (secondary, primary) =
        when (stage) {
            CombatPanelModel.Stage.Idle -> return
            is CombatPanelModel.Stage.Declaring -> Res.string.combat_cancel to Res.string.combat_roll
            is CombatPanelModel.Stage.Rolling -> null to Res.string.combat_continue
            is CombatPanelModel.Stage.Played -> null to Res.string.combat_continue
            is CombatPanelModel.Stage.Advancing -> Res.string.combat_no_advance to Res.string.combat_advance
        }
    val enabled =
        when (stage) {
            is CombatPanelModel.Stage.Declaring -> stage.odds != null
            is CombatPanelModel.Stage.Rolling -> false
            else -> true
        }
    val onPrimary = if (stage is CombatPanelModel.Stage.Played) onContinue else onConfirm
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (secondary != null) {
            OutlinedButton(onCancel, Modifier.weight(1f).heightIn(min = 44.dp), contentPadding = BUTTON_PADDING) {
                Text(stringResource(secondary), textAlign = TextAlign.Center, maxLines = 2)
            }
        }
        // The main action last, under the thumb (ADR 0007).
        Button(
            onPrimary,
            Modifier.weight(1f).heightIn(min = 44.dp),
            enabled = enabled,
            contentPadding = BUTTON_PADDING,
        ) {
            Text(stringResource(primary), textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
private fun Declaring(
    context: GameContext,
    stage: CombatPanelModel.Stage.Declaring,
    content: Color,
) {
    if (stage.kind == BattleKind.COMBINED) {
        Text(stringResource(Res.string.combat_combined), color = AppColors["warning"], fontSize = 15.sp)
    }
    val odds = stage.odds
    if (odds != null) {
        val (win, tie, lose) = wholePercents(odds)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.combat_win_probability), color = content, fontSize = 15.sp)
            Text(
                percent(win),
                color = content,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(1f),
            )
        }
        ProbabilityBar(odds)
        Text(
            listOf(
                stringResource(Res.string.combat_win, percent(win)),
                stringResource(Res.string.combat_tie, percent(tie)),
                stringResource(Res.string.combat_lose, percent(lose)),
            ).joinToString("   "),
            color = AppColors["on-surface-variant"],
            fontSize = 13.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text(
            stringResource(
                Res.string.combat_expected,
                decimal(odds.expectedAttackerLosses),
                decimal(odds.expectedDefenderLosses),
            ),
            color = content,
            fontSize = 14.sp,
        )
    } else {
        stage.rejection?.let { RuleHelpLine(RuleHelp(rejectionText(it), ChapterId.COMBAT), AppColors["error"]) }
    }
    // Below the odds: with long names, modifiers or many counters they fill the panel of a phone on their own.
    Sides(context, stage.attackers, stage.defenders, content)
    CombatHint(Res.string.combat_hint_declaring, content)
    SeeCombatRule(stage.attackers + stage.defenders)
}

/** Win in brass, no effect and lose in the greys of DESIGN («Barra de probabilidad»). */
@Composable
private fun ProbabilityBar(odds: CombatPanelModel.Odds) {
    Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))) {
        for ((share, color) in listOf(odds.win to AppColors.primary, odds.noEffect to TIE, odds.lose to LOSE)) {
            if (share > 0) Box(Modifier.weight(share.toFloat()).fillMaxHeight().background(color))
        }
    }
}

/** Attackers and defenders in two columns, side by side. */
@Composable
private fun Sides(
    context: GameContext,
    attackers: List<Fighter>,
    defenders: List<Fighter>,
    content: Color,
) {
    if (attackers.isEmpty() && defenders.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Fighters(context, Res.string.combat_attackers, attackers, content, Modifier.weight(1f))
        Fighters(context, Res.string.combat_defenders, defenders, content, Modifier.weight(1f))
    }
}

/** «See rule» for the combat chapter when some counter of [fighters] has a modifier and the game offers the rulebook. */
@Composable
private fun SeeCombatRule(fighters: List<Fighter>) {
    val open = LocalOpenRule.current ?: return
    if (fighters.none { it.modifiers.isNotEmpty() }) return
    TextButton(onClick = { open(ChapterId.COMBAT) }) { Text(stringResource(Res.string.rb_help_see_rule)) }
}

@Composable
private fun Fighters(
    context: GameContext,
    label: org.jetbrains.compose.resources.StringResource,
    fighters: List<Fighter>,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(label).uppercase(), color = AppColors["on-surface-variant"], fontSize = 12.sp)
        for (fighter in fighters) {
            val name = counterName(context, fighter.id)
            val text =
                if (fighter.rollBonus > 0) {
                    stringResource(Res.string.combat_fighter_bonus, name, fighter.factor, fighter.rollBonus)
                } else {
                    stringResource(Res.string.combat_fighter, name, fighter.factor)
                }
            // The name (on more lines only if the column is narrow, as in the side panel) and the factor,
            // with the bonus, at the end. The whole text, for the screen reader.
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = text },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WholeWordsText(
                    name,
                    style = LocalTextStyle.current.copy(fontSize = 14.sp),
                    color = content,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    if (fighter.rollBonus > 0) "${fighter.factor} +${fighter.rollBonus}" else "${fighter.factor}",
                    color = content,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            // What changes its values, as the engine applied it.
            if (fighter.modifiers.isNotEmpty()) {
                Text(
                    fighter.modifiers.map { modifierText(it) }.joinToString(" · "),
                    color = AppColors["on-surface-variant"],
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun Rolling(
    context: GameContext,
    stage: CombatPanelModel.Stage.Rolling,
    progress: Float,
    content: Color,
) {
    val outcome = stage.outcome
    val moment = DiceRoll.Timeline(outcome.rounds.size).at(progress)
    // Between the rounds of a tie, the dice of the one that tied at rest and why they roll again.
    val text = if (moment.pausing) Res.string.combat_tie_reroll else Res.string.combat_rolling
    Text(stringResource(text), color = content, fontSize = 15.sp)
    outcome.rounds.getOrNull(moment.round)?.let { DiceGroups(stage.faces, it, moment.round, moment.progress) }
    Sides(context, outcome.attackers, outcome.defenders, content)
}

@Composable
private fun Played(
    context: GameContext,
    outcome: CombatPanelModel.Outcome,
    content: Color,
) {
    // The dice where they stopped, the round that decided, and the verdict right under them, so that a phone shows
    // both without scrolling; then what each die made, round after round.
    outcome.rounds.lastOrNull()?.let {
        DiceGroups(context.ruleset.config.combat.system.faces, it, outcome.rounds.lastIndex, progress = 1f)
    }
    Verdict(context, outcome, content)
    val several = outcome.rounds.size > 1
    outcome.rounds.forEachIndexed { index, round ->
        if (several) Text(stringResource(Res.string.combat_round, index + 1), color = content, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.combat_attackers).uppercase(),
                    color = AppColors["on-surface-variant"],
                    fontSize = 12.sp,
                )
                Totals(round.attackerFaces, round.attacker, content)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.combat_defenders).uppercase(),
                    color = AppColors["on-surface-variant"],
                    fontSize = 12.sp,
                )
                Totals(round.defenderFaces, round.defender, content)
            }
        }
    }
}

/** What each die of a side made: its face and, with the factors and bonuses, its result. */
@Composable
private fun Totals(
    faces: List<Int>,
    results: List<Int>,
    content: Color,
) {
    faces.forEachIndexed { i, face ->
        Text(stringResource(Res.string.combat_face, face, results[i]), color = content, fontSize = 15.sp)
    }
}

@Composable
private fun Verdict(
    context: GameContext,
    outcome: CombatPanelModel.Outcome,
    content: Color,
) {
    val verdict =
        when (outcome.winner) {
            CombatWinner.ATTACKER -> Res.string.combat_attacker_wins
            CombatWinner.DEFENDER -> Res.string.combat_defender_wins
            null -> Res.string.combat_no_effect
        }
    // On a phone too short for the dice and the verdict, the panel scrolls to the verdict when it appears.
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(inView) { inView.bringIntoView() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AppColors["primary-container"])
            .padding(12.dp)
            // Read out when the dice stop, without interrupting.
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(verdict).uppercase(),
            color = AppColors["on-primary-container"],
            style = AppTheme.type.headlineLg,
            modifier = Modifier.bringIntoViewRequester(inView).semantics { heading() },
        )
        if (outcome.casualtyRolls.isNotEmpty()) {
            Text(
                stringResource(Res.string.combat_casualty_rolls, outcome.casualtyRolls.joinToString(" · ")),
                color = content,
                fontSize = 14.sp,
            )
        }
        for ((text, counters) in casualties(outcome)) {
            Text(stringResource(text, names(context, counters)), color = content, fontSize = 14.sp)
        }
        for (check in outcome.standChecks) {
            val text =
                when {
                    check.held -> Res.string.combat_stand_held
                    check.fate == CombatPanelModel.StandCheck.Fate.ELIMINATED -> Res.string.combat_stand_eliminated
                    check.fate == CombatPanelModel.StandCheck.Fate.RETREATED -> Res.string.combat_stand_retreated
                    else -> Res.string.combat_stand_failed
                }
            Text(
                standText(context, text, check),
                color = content,
                fontSize = 14.sp,
            )
        }
        if (outcome.noLosses) {
            Text(stringResource(Res.string.combat_no_losses), color = content, fontSize = 14.sp)
        }
    }
}

/** A sentence about the counter of [check], with its type and nation as words of it. */
@Composable
internal fun standText(
    context: GameContext,
    text: StringResource,
    check: CombatPanelModel.StandCheck,
): String {
    val counter = context.counter(check.counter)
    val type = counter?.let { stringResource(typeName(it.type)).lowercase() }.orEmpty()
    val nation = counter?.let { nationName(context, it.nation) } ?: check.counter.value
    return stringResource(text, type, nation, check.face)
}

/**
 * What each side lost, with the counters of each line; only the lines with some. The panel only shows the
 * combats of the person at the device, always as the attacker: the defenders are the enemy.
 */
internal fun casualties(outcome: CombatPanelModel.Outcome): List<Pair<StringResource, List<CounterId>>> =
    listOf(
        Res.string.combat_eliminated_enemy to outcome.defendersEliminated,
        Res.string.combat_retreated_enemy to outcome.defendersRetreated,
        Res.string.combat_eliminated_own to outcome.attackersEliminated,
        Res.string.combat_retreated_own to outcome.attackersRetreated,
    ).filter { (_, counters) -> counters.isNotEmpty() }

@Composable
private fun names(
    context: GameContext,
    counters: List<CounterId>,
): String {
    val list = counters.map { counterName(context, it) }
    return list.joinToString(", ")
}

/** A line of help of the panel, as the last block of the declaration. */
@Composable
internal fun CombatHint(
    text: org.jetbrains.compose.resources.StringResource,
    content: Color,
) = Text(stringResource(text), color = content, fontSize = 14.sp)

/**
 * Probabilities that add up to 1 as the whole percentages the panel shows, which add up to 100: each one
 * rounded down, and the points left over to the largest remainders (ties to the first).
 */
fun wholePercents(shares: List<Double>): List<Int> {
    val exact = shares.map { it * 100 }
    val floors = exact.map { floor(it).toInt() }
    val left = (100 - floors.sum()).coerceIn(0, shares.size)
    val bonus =
        exact.indices
            .sortedWith(compareByDescending<Int> { exact[it] - floors[it] }.thenBy { it })
            .take(left)
            .toSet()
    return floors.mapIndexed { index, value -> if (index in bonus) value + 1 else value }
}

/** The odds of [odds] as whole percentages: win, no effect and lose, adding up to 100. */
fun wholePercents(odds: CombatPanelModel.Odds): List<Int> = wholePercents(listOf(odds.win, odds.noEffect, odds.lose))

/** A whole percentage, written as the language writes it. */
@Composable
private fun percent(whole: Int): String = stringResource(Res.string.combat_percent, whole)

/** A number with one decimal, with the decimal separator of the language. */
@Composable
private fun decimal(value: Double): String {
    val tenths = (value * 10).roundToInt()
    return stringResource(Res.string.combat_decimal, tenths / 10, tenths % 10)
}

/** The text of a rejection of the engine, with a general one for the rest. */
internal fun rejectionText(reason: Rejection): org.jetbrains.compose.resources.StringResource =
    when (reason) {
        is CombatRejection.AlreadyFought -> Res.string.combat_reject_already_fought
        is CombatRejection.EmptyTarget -> Res.string.combat_reject_empty_target
        CombatRejection.MixedTypes -> Res.string.combat_reject_mixed_types
        is CombatRejection.CombinedAgainstMountain -> Res.string.combat_reject_mountain
        is CombatRejection.TooManyCounters -> Res.string.combat_reject_too_many
        is CombatRejection.NotAdjacent -> Res.string.combat_reject_not_adjacent
        is CombatRejection.NoAttackerNextTo -> Res.string.combat_reject_no_attacker_next
        CombatRejection.MixedDefenderSides -> Res.string.combat_reject_mixed_sides
        is CombatRejection.ObligationIgnored -> Res.string.combat_reject_obligation
        is DiplomacyRejection.NotAnEnemy -> Res.string.combat_reject_not_enemy
        is DiplomacyRejection.CannotBeAttacked -> Res.string.combat_reject_cannot_be_attacked
        is DiplomacyRejection.AggressorNotAtWar -> Res.string.combat_reject_not_at_war
        else -> Res.string.combat_reject_other
    }

/** Space between the blocks of the panel. */
internal const val COMBAT_GAP = 8

/** Room at the sides of the text of a button, which is centred: little, for it to fit in the panel beside the board. */
private val BUTTON_PADDING = PaddingValues(horizontal = 8.dp, vertical = 8.dp)

/** No effect: `secondary` (#9aa3ad), as DESIGN asks. */
private val TIE = AppColors["secondary"]

/** Lose: #4d5866 of DESIGN («Barra de probabilidad»), not a token of the palette. */
private val LOSE = Color(0xFF4D5866)

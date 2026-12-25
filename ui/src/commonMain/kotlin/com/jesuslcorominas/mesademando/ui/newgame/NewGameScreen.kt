package com.jesuslcorominas.mesademando.ui.newgame

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.RuleBlock
import com.jesuslcorominas.mesademando.core.setup.GameSetup
import com.jesuslcorominas.mesademando.ui.components.Chevron
import com.jesuslcorominas.mesademando.ui.components.ChevronDirection
import com.jesuslcorominas.mesademando.ui.components.GroupRow
import com.jesuslcorominas.mesademando.ui.components.Hint
import com.jesuslcorominas.mesademando.ui.components.OptionCard
import com.jesuslcorominas.mesademando.ui.components.PrimaryButton
import com.jesuslcorominas.mesademando.ui.components.RowDivider
import com.jesuslcorominas.mesademando.ui.components.RowGroup
import com.jesuslcorominas.mesademando.ui.components.ScreenHeader
import com.jesuslcorominas.mesademando.ui.components.SectionLabel
import com.jesuslcorominas.mesademando.ui.components.Segmented
import com.jesuslcorominas.mesademando.ui.components.SideSwatch
import com.jesuslcorominas.mesademando.ui.components.VictoryGoalsText
import com.jesuslcorominas.mesademando.ui.components.joinedList
import com.jesuslcorominas.mesademando.ui.components.label
import com.jesuslcorominas.mesademando.ui.components.setupFacts
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.navigation.LocalWindowWidthClass
import com.jesuslcorominas.mesademando.ui.navigation.MENU_COLUMN_WIDTH
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.navigation.WindowWidthClass
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.after_last_turn
import com.jesuslcorominas.mesademando.ui.resources.after_last_turn_draw
import com.jesuslcorominas.mesademando.ui.resources.after_last_turn_keep_playing
import com.jesuslcorominas.mesademando.ui.resources.difficulty_easy
import com.jesuslcorominas.mesademando.ui.resources.difficulty_hard
import com.jesuslcorominas.mesademando.ui.resources.difficulty_normal
import com.jesuslcorominas.mesademando.ui.resources.goals_title
import com.jesuslcorominas.mesademando.ui.resources.new_game_title
import com.jesuslcorominas.mesademando.ui.resources.options_hide
import com.jesuslcorominas.mesademando.ui.resources.options_hint
import com.jesuslcorominas.mesademando.ui.resources.options_show
import com.jesuslcorominas.mesademando.ui.resources.rules_changed
import com.jesuslcorominas.mesademando.ui.resources.seat_ai_difficulty
import com.jesuslcorominas.mesademando.ui.resources.seat_player
import com.jesuslcorominas.mesademando.ui.resources.seat_you
import com.jesuslcorominas.mesademando.ui.resources.section_campaign
import com.jesuslcorominas.mesademando.ui.resources.section_difficulty
import com.jesuslcorominas.mesademando.ui.resources.section_options
import com.jesuslcorominas.mesademando.ui.resources.section_rules
import com.jesuslcorominas.mesademando.ui.resources.section_sides
import com.jesuslcorominas.mesademando.ui.resources.sides_hint
import com.jesuslcorominas.mesademando.ui.resources.sides_need_yours
import com.jesuslcorominas.mesademando.ui.resources.start_game
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

internal fun AiDifficulty.label(): StringResource =
    when (this) {
        AiDifficulty.EASY -> Res.string.difficulty_easy
        AiDifficulty.NORMAL -> Res.string.difficulty_normal
        AiDifficulty.HARD -> Res.string.difficulty_hard
    }

/**
 * New game against the AI (mocks `NuevaPartida` and `MenuTablet`): one column, or two panels in a wide
 * window with the chosen campaign on the left and the options on the right.
 */
@Composable
internal fun NewGameScreen(
    library: GameLibrary,
    onBack: () -> Unit,
    onStart: (GameSession) -> Unit,
) {
    var model by remember(library) { mutableStateOf(NewGameModel.initial(library)) }
    val wide = LocalWindowWidthClass.current == WindowWidthClass.EXPANDED
    val start = { onStart(model.start(Random.nextLong())) }
    MenuFrame(wide = wide) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = AppSpacing.xxl)) {
            ScreenHeader(stringResource(Res.string.new_game_title), onBack)
            if (wide) {
                Row(
                    Modifier.fillMaxSize().padding(bottom = AppSpacing.xxl),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxl),
                ) {
                    SetupSummary(model, Modifier.weight(1f).fillMaxHeight().padding(top = AppSpacing.xxl))
                    Column(Modifier.width(MENU_COLUMN_WIDTH).fillMaxHeight()) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            // The panel on the left already gives the description and how to win.
                            NewGameOptions(model, withSummary = false) { model = it }
                        }
                        Spacer(Modifier.height(AppSpacing.lg))
                        PrimaryButton(stringResource(Res.string.start_game), start, enabled = model.canStart)
                    }
                }
            } else {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    NewGameOptions(model, withSummary = true) { model = it }
                    Spacer(Modifier.height(AppSpacing.xxl))
                }
                PrimaryButton(
                    stringResource(Res.string.start_game),
                    start,
                    enabled = model.canStart,
                    modifier = Modifier.padding(bottom = AppSpacing.lg),
                )
            }
        }
    }
}

/** The scroll of the summary, back at the top when the player chooses another setup. */
@Composable
internal fun rememberSummaryScroll(setupId: String): ScrollState = remember(setupId) { ScrollState(0) }

/** The left panel in a wide window: what the chosen campaign is. The map preview comes with the board. */
@Composable
private fun SetupSummary(
    model: NewGameModel,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadii.xl)
    val playable = model.setup
    Column(
        modifier
            .clip(shape)
            .background(AppColors.surfaceContainer)
            .border(1.dp, AppColors.outlineVariant, shape)
            // A long description must not be cut in a low window.
            .verticalScroll(rememberSummaryScroll(playable.setup.id))
            .padding(AppSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Text(playable.setup.name, style = AppTheme.type.headlineLg, color = AppColors.onSurface)
        Text(setupFacts(playable.setup), style = AppTheme.type.bodyLg, color = AppColors.onSurfaceVariant)
        Text(playable.map.name, style = AppTheme.type.bodyLg, color = AppColors.onSurfaceVariant)
        SetupDescription(playable.setup)
        Spacer(Modifier.height(AppSpacing.sm))
        playable.sides.forEach { side ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                SideSwatch(side)
                Text(
                    sideName(side),
                    style = AppTheme.type.bodyLg,
                    color = AppColors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(seatText(model, side), style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(AppSpacing.sm))
        Text(model.preset.name, style = AppTheme.type.titleLg, color = AppColors.onSurface)
        RulesChangedHint(model)
        Spacer(Modifier.height(AppSpacing.sm))
        Text(
            stringResource(Res.string.goals_title),
            style = AppTheme.type.titleLg,
            color = AppColors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        HowToWin(model)
    }
}

/** How to win the game as it is chosen now: it follows the setup, the rules and every loose option. */
@Composable
private fun HowToWin(model: NewGameModel) {
    val goals = remember(model.setupId, model.rulesConfig) { model.victoryGoals() }
    VictoryGoalsText(goals, model.setup.map)
}

/** The text that puts [setup] in context, as the data give it; nothing when it has none. */
@Composable
private fun SetupDescription(
    setup: GameSetup,
    modifier: Modifier = Modifier,
) {
    val description = setup.description ?: return
    Text(description, style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant, modifier = modifier)
}

@Composable
private fun seatText(
    model: NewGameModel,
    side: Side,
): String =
    when (val seat = model.seats.getValue(side)) {
        is Seat.Player ->
            if (model.isHotseat) {
                stringResource(Res.string.seat_player, seat.number)
            } else {
                stringResource(Res.string.seat_you)
            }
        Seat.Ai -> stringResource(Res.string.seat_ai_difficulty, stringResource(model.difficulty.label()))
    }

@Composable
private fun RulesChangedHint(model: NewGameModel) {
    val description = model.rulesDescription
    if (description.changedBlocks.isEmpty()) return
    val changes = joinedList(description.changedBlocks.keys.map { stringResource(it.label()) })
    Hint(stringResource(Res.string.rules_changed, changes), color = AppColors.warning)
}

@Composable
private fun NewGameOptions(
    model: NewGameModel,
    withSummary: Boolean,
    onChange: (NewGameModel) -> Unit,
) {
    val setups = model.library.setups
    SectionLabel(stringResource(Res.string.section_campaign))
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        setups.forEach { playable ->
            OptionCard(
                title = playable.setup.name,
                subtitle = setupFacts(playable.setup),
                selected = playable.setup.id == model.setupId,
                onClick = { onChange(model.selectSetup(playable.setup.id)) },
            )
        }
    }
    if (withSummary) SetupDescription(model.setup.setup, Modifier.padding(top = AppSpacing.md))

    val presets = model.setup.presets
    SectionLabel(stringResource(Res.string.section_rules))
    Segmented(presets.map { it.id to it.name }, model.presetId, { onChange(model.selectPreset(it)) })
    RulesChangedHint(model)
    if (withSummary) {
        SectionLabel(stringResource(Res.string.goals_title))
        HowToWin(model)
    }

    OptionsToggle(model.optionsExpanded) { onChange(model.toggleOptions()) }
    if (model.optionsExpanded) {
        Hint(stringResource(Res.string.options_hint))
        if (presets.size > 1) {
            RuleBlock.entries.forEach { block ->
                Text(
                    stringResource(block.label()),
                    style = AppTheme.type.labelLg,
                    color = AppColors.onSurface,
                    modifier = Modifier.padding(top = AppSpacing.lg, bottom = AppSpacing.xs),
                )
                Segmented(
                    presets.map { it.id to it.name },
                    model.sourceOf(block).id,
                    { onChange(model.selectBlockSource(block, it)) },
                )
            }
        }
        Text(
            stringResource(Res.string.after_last_turn, model.setup.setup.lastTurn),
            style = AppTheme.type.labelLg,
            color = AppColors.onSurface,
            modifier = Modifier.padding(top = AppSpacing.lg, bottom = AppSpacing.xs),
        )
        Segmented(
            listOf(
                AfterLastTurn.DRAW to stringResource(Res.string.after_last_turn_draw),
                AfterLastTurn.KEEP_PLAYING to stringResource(Res.string.after_last_turn_keep_playing),
            ),
            model.afterLastTurn,
            { onChange(model.selectAfterLastTurn(it)) },
        )
    }

    SectionLabel(stringResource(Res.string.section_sides))
    RowGroup {
        model.setup.sides.forEachIndexed { index, side ->
            if (index > 0) RowDivider()
            SeatRow(model, side) { onChange(model.selectSeat(side, it)) }
        }
    }
    if (model.canStart) {
        Hint(stringResource(Res.string.sides_hint))
    } else {
        Hint(stringResource(Res.string.sides_need_yours), color = AppColors["error"])
    }

    if (model.showsDifficulty) {
        SectionLabel(stringResource(Res.string.section_difficulty))
        Segmented(
            AiDifficulty.entries.map { it to stringResource(it.label()) },
            model.difficulty,
            { onChange(model.selectDifficulty(it)) },
        )
    }
}

@Composable
private fun OptionsToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val state = stringResource(if (expanded) Res.string.options_hide else Res.string.options_show)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.lg)
            .clip(RoundedCornerShape(AppRadii.md))
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .heightIn(min = AppSpacing.touchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.section_options).uppercase(),
            style = AppTheme.type.labelSm,
            color = AppColors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Chevron(if (expanded) ChevronDirection.UP else ChevronDirection.DOWN)
    }
}

/** A side and who plays it; tapping the row goes to the next player, and after the last one to the AI. */
@Composable
private fun SeatRow(
    model: NewGameModel,
    side: Side,
    onSeat: (Seat) -> Unit,
) {
    val seat = model.seats.getValue(side)
    val seatLabel = seatText(model, side)
    GroupRow(
        Modifier
            .clickable(role = Role.Button) { onSeat(model.nextSeat(side)) }
            .semantics { stateDescription = seatLabel },
    ) {
        SideSwatch(side)
        Text(sideName(side), style = AppTheme.type.bodyLg, color = AppColors.onSurface, modifier = Modifier.weight(1f))
        SeatChip(seat, seatLabel)
    }
}

@Composable
private fun SeatChip(
    seat: Seat,
    label: String,
) {
    val you = seat is Seat.Player
    Box(
        Modifier
            .clip(RoundedCornerShape(AppRadii.full))
            .background(if (you) AppColors.primary else AppColors.surfaceContainerHigh)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
    ) {
        Text(
            label,
            style = AppTheme.type.labelLg,
            color = if (you) AppColors.onPrimary else AppColors.onSurface,
        )
    }
}

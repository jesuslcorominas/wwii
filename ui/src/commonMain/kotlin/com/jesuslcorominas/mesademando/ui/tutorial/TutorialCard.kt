package com.jesuslcorominas.mesademando.ui.tutorial

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.components.PrimaryButton
import com.jesuslcorominas.mesademando.ui.components.sideName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.rb_help_see_rule
import com.jesuslcorominas.mesademando.ui.resources.tut_collapse
import com.jesuslcorominas.mesademando.ui.resources.tut_exit
import com.jesuslcorominas.mesademando.ui.resources.tut_expand
import com.jesuslcorominas.mesademando.ui.resources.tut_finish
import com.jesuslcorominas.mesademando.ui.resources.tut_next
import com.jesuslcorominas.mesademando.ui.resources.tut_state_collapsed
import com.jesuslcorominas.mesademando.ui.resources.tut_state_expanded
import com.jesuslcorominas.mesademando.ui.resources.tut_step_of
import com.jesuslcorominas.mesademando.ui.rulebook.LocalOpenRule
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The card of the step of [run], at the top of the map it is drawn over. It takes at most a share of the height
 * of the map: the text of the step scrolls inside it and the buttons stay in view. Taps on the card stay on it;
 * the rest of the map keeps its gestures.
 *
 * [scenario], [side] (the one the person plays) and [objectiveCities] are the arguments of the text of the step.
 */
@Composable
internal fun BoxScope.TutorialCard(
    run: TutorialRun,
    scenario: String,
    side: Side,
    objectiveCities: Int,
    onNext: () -> Unit,
    onExit: () -> Unit,
) {
    val openRule = LocalOpenRule.current
    val step = run.step
    val steps = TutorialScript.steps.size
    val shape = RoundedCornerShape(AppRadii.lg)
    // Folded, only the line of the step is left; each new step opens it again, to be seen.
    var expanded by remember(run.current) { mutableStateOf(true) }
    // The fold button sits over the top end corner of the card; the line of the step and the title leave it room.
    val foldRoom = AppSpacing.touchTarget - AppSpacing.md
    BoxWithConstraints(Modifier.matchParentSize()) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(AppSpacing.sm)
                .widthIn(max = MAX_WIDTH.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight * MAX_MAP_SHARE)
                .testTag(TUTORIAL_CARD_TEST_TAG)
                .clip(shape)
                .background(AppColors.surfaceContainer)
                .border(1.dp, AppColors.primary, shape)
                // Without it a tap on the card would reach the map under it.
                .pointerInput(Unit) {},
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppSpacing.touchTarget)
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(end = foldRoom),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    Text(
                        stringResource(Res.string.tut_step_of, run.current, steps),
                        style = AppTheme.type.labelMd,
                        color = AppColors.onSurfaceVariant,
                    )
                    if (!expanded) {
                        Text(
                            stringResource(step.title),
                            style = AppTheme.type.labelMd,
                            color = AppColors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (expanded) {
                    StepContent(run, step.title, step.body, scenario, side, objectiveCities, foldRoom)
                    // One row, to leave the height to the text: the two secondary buttons share what the main one
                    // leaves.
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        SideButton(stringResource(Res.string.tut_exit), onExit)
                        if (openRule != null) {
                            SideButton(stringResource(Res.string.rb_help_see_rule), { openRule(step.chapter) })
                        }
                        PrimaryButton(
                            stringResource(if (run.current == steps) Res.string.tut_finish else Res.string.tut_next),
                            onNext,
                            Modifier.width(IntrinsicSize.Max),
                            large = false,
                        )
                    }
                }
            }
            FoldButton(expanded, onClick = { expanded = !expanded }, Modifier.align(Alignment.TopEnd))
        }
    }
}

/** The title and the text of the step, which scroll; the title leaves [foldRoom] at its end for the fold button. */
@Composable
private fun ColumnScope.StepContent(
    run: TutorialRun,
    title: StringResource,
    body: StringResource,
    scenario: String,
    side: Side,
    objectiveCities: Int,
    foldRoom: Dp,
) {
    // Each step starts at the top of its text.
    val scroll = remember(run.current) { ScrollState(0) }
    Column(
        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        Text(
            stringResource(title),
            style = AppTheme.type.titleMd,
            color = AppColors.onSurface,
            modifier = Modifier.padding(end = foldRoom).semantics { heading() },
        )
        Text(
            stringResource(body, scenario, sideName(side), objectiveCities),
            style = AppTheme.type.bodySm,
            color = AppColors.onSurface,
        )
    }
}

/** A secondary button of the card; a long text goes to a second line. */
@Composable
private fun RowScope.SideButton(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.touchTarget),
        contentPadding = PaddingValues(horizontal = AppSpacing.xs),
    ) {
        Text(text, textAlign = TextAlign.Center)
    }
}

/** The button that folds the card to the line of its step ([expanded]) or opens it again. */
@Composable
private fun FoldButton(
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(if (expanded) Res.string.tut_collapse else Res.string.tut_expand)
    val state = stringResource(if (expanded) Res.string.tut_state_expanded else Res.string.tut_state_collapsed)
    val color = AppColors.onSurface
    Box(
        modifier
            .size(AppSpacing.touchTarget)
            .clip(RoundedCornerShape(AppRadii.md))
            // Opaque, so text scrolled under it does not show through.
            .background(AppColors.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val stroke = size.minDimension * 0.1f
            // A chevron that points up to fold and down to open.
            val (tip, ends) = if (expanded) 0.35f to 0.65f else 0.65f to 0.35f
            val apex = Offset(size.width * 0.5f, size.height * tip)
            drawLine(color, Offset(size.width * 0.2f, size.height * ends), apex, stroke, StrokeCap.Round)
            drawLine(color, Offset(size.width * 0.8f, size.height * ends), apex, stroke, StrokeCap.Round)
        }
    }
}

/** Test tag of the card of the step. */
internal const val TUTORIAL_CARD_TEST_TAG = "tutorial-card"

/** Share of the height of the map the card may take, so there is always map to play on under it. */
private const val MAX_MAP_SHARE = 0.7f

/** Widest the card gets, so its lines stay readable on a wide map. */
private const val MAX_WIDTH = 480

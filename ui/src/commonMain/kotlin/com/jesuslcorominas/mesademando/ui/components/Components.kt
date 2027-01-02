package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.back
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppComponentSizes
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

private const val DISABLED_ALPHA = 0.38f

/** Direction of a [Chevron]. */
internal enum class ChevronDirection { LEFT, RIGHT, DOWN, UP }

/** Thin chevron drawn in code: the interface has no icon font. */
@Composable
internal fun Chevron(
    direction: ChevronDirection,
    modifier: Modifier = Modifier,
    color: Color = AppColors.onSurfaceVariant,
    size: Dp = 16.dp,
) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val (a, b, c) =
            when (direction) {
                ChevronDirection.LEFT ->
                    Triple(
                        Offset(s * 0.65f, s * 0.15f),
                        Offset(s * 0.3f, s * 0.5f),
                        Offset(
                            s * 0.65f,
                            s * 0.85f,
                        ),
                    )
                ChevronDirection.RIGHT ->
                    Triple(
                        Offset(s * 0.35f, s * 0.15f),
                        Offset(s * 0.7f, s * 0.5f),
                        Offset(
                            s * 0.35f,
                            s * 0.85f,
                        ),
                    )
                ChevronDirection.DOWN ->
                    Triple(
                        Offset(s * 0.15f, s * 0.35f),
                        Offset(s * 0.5f, s * 0.7f),
                        Offset(
                            s * 0.85f,
                            s * 0.35f,
                        ),
                    )
                ChevronDirection.UP ->
                    Triple(
                        Offset(s * 0.15f, s * 0.65f),
                        Offset(s * 0.5f, s * 0.3f),
                        Offset(
                            s * 0.85f,
                            s * 0.65f,
                        ),
                    )
            }
        val stroke = s * 0.12f
        drawLine(color, a, b, stroke, StrokeCap.Round)
        drawLine(color, b, c, stroke, StrokeCap.Round)
    }
}

/** Title of a screen with an optional back arrow, as in the mocks. */
@Composable
internal fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(top = AppSpacing.lg, bottom = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            val back = stringResource(Res.string.back)
            Box(
                Modifier
                    .size(AppSpacing.touchTarget + AppSpacing.xs)
                    .clip(RoundedCornerShape(AppRadii.md))
                    .clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = back },
                contentAlignment = Alignment.Center,
            ) {
                Chevron(ChevronDirection.LEFT, color = AppColors.onSurface, size = 22.dp)
            }
            Spacer(Modifier.width(AppSpacing.sm))
        }
        Text(
            title,
            style = AppTheme.type.headlineMd,
            color = AppColors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** Uppercase label above a group of controls (`section-label`). */
@Composable
internal fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text.uppercase(),
        style = AppTheme.type.labelSm,
        color = AppColors.onSurfaceVariant,
        modifier = modifier.padding(top = AppSpacing.xxl, bottom = AppSpacing.sm).semantics { heading() },
    )
}

/** Small explanatory text under a group. */
@Composable
internal fun Hint(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AppColors.onSurfaceVariant,
) {
    Text(text, style = AppTheme.type.bodyMd, color = color, modifier = modifier.padding(top = AppSpacing.sm))
}

/** Selectable card (`option-card`): brass border when selected. */
@Composable
internal fun OptionCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: String? = null,
) {
    val shape = RoundedCornerShape(AppRadii.lg)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) AppColors.surfaceContainerHigh else AppColors.surfaceContainer)
            .border(if (selected) 2.dp else 1.dp, if (selected) AppColors.primary else AppColors.outlineVariant, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = AppComponentSizes["list-row.height"])
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.titleMd, color = AppColors.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Text(trailing, style = AppTheme.type.bodyMd, color = AppColors.onSurfaceVariant, textAlign = TextAlign.End)
        }
    }
}

/** Segmented control (`segmented-control`): one of a few options, the chosen one in brass. */
@Composable
internal fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val outer = RoundedCornerShape(AppRadii.md)
    SegmentedCells(
        modifier
            .fillMaxWidth()
            .clip(outer)
            .background(AppColors.surfaceContainer)
            .border(1.dp, AppColors.outlineVariant, outer)
            .padding(AppSpacing.xxs)
            .selectableGroup(),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                Modifier
                    .heightIn(min = AppComponentSizes["button-primary.height"])
                    .clip(RoundedCornerShape(AppRadii.sm))
                    .background(if (isSelected) AppColors.primary else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(value) }
                    .padding(horizontal = AppSpacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = AppTheme.type.labelLg,
                    color = if (isSelected) AppColors.onPrimary else AppColors.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * The cells of a [Segmented], side by side with the same width. A cell whose longest word needs more takes it
 * from the others, and when the words do not fit side by side the cells are stacked.
 */
@Composable
private fun SegmentedCells(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { cells, constraints ->
        val gap = AppSpacing.xxs.roundToPx()
        val width = constraints.maxWidth
        val widths =
            sharedWidths(
                available = width - gap * (cells.size - 1),
                needed = cells.map { it.minIntrinsicWidth(Constraints.Infinity) },
            )
        val placeables =
            cells.mapIndexed { index, cell -> cell.measure(Constraints.fixedWidth(widths?.get(index) ?: width)) }
        val gaps = gap * (placeables.size - 1).coerceAtLeast(0)
        val height =
            if (widths == null) placeables.sumOf { it.height } + gaps else placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            var offset = 0
            placeables.forEach { cell ->
                if (widths == null) cell.placeRelative(0, offset) else cell.placeRelative(offset, 0)
                offset += (if (widths == null) cell.height else cell.width) + gap
            }
        }
    }
}

/**
 * [available] shared equally among as many cells as [needed] has, except those that need more than their
 * share, which get what they need. Null when they do not all fit.
 */
private fun sharedWidths(
    available: Int,
    needed: List<Int>,
): List<Int>? {
    if (needed.sum() > available) return null
    var wide = emptySet<Int>()
    while (true) {
        val others = needed.indices - wide
        val left = available - wide.sumOf { needed[it] }
        val more = others.filter { needed[it] * others.size > left }
        if (more.isEmpty()) {
            return needed.mapIndexed { index, width ->
                val place = others.indexOf(index)
                if (place < 0) width else left / others.size + if (place < left % others.size) 1 else 0
            }
        }
        wide = wide + more
    }
}

/** Card holding rows separated by thin lines, as the groups of the settings mock. */
@Composable
internal fun RowGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(AppRadii.lg)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.surfaceContainer)
            .border(1.dp, AppColors.outlineVariant, shape),
        content = content,
    )
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(color = AppColors.outlineVariant, thickness = 1.dp)
}

/** Base row of a [RowGroup] (`list-row`). */
@Composable
internal fun GroupRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentSizes["list-row.height"])
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        content = content,
    )
}

/**
 * A [title] with a [value] at the end of the row. When the longest word of the title does not fit beside the
 * value, the value goes below it, so no word is broken.
 */
@Composable
internal fun TitleAndValue(
    title: @Composable () -> Unit,
    value: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(listOf(title, value), modifier) { (titles, values), constraints ->
        val gap = AppSpacing.md.roundToPx()
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val valuePlaceable = values.single().measure(loose)
        val left = width - valuePlaceable.width - gap
        val beside = titles.single().minIntrinsicWidth(Constraints.Infinity) <= left
        val titlePlaceable = titles.single().measure(if (beside) loose.copy(maxWidth = left) else loose)
        if (beside) {
            val height = maxOf(titlePlaceable.height, valuePlaceable.height)
            layout(width, height) {
                titlePlaceable.placeRelative(0, Alignment.CenterVertically.align(titlePlaceable.height, height))
                valuePlaceable.placeRelative(
                    width - valuePlaceable.width,
                    Alignment.CenterVertically.align(valuePlaceable.height, height),
                )
            }
        } else {
            val below = titlePlaceable.height + AppSpacing.xs.roundToPx()
            layout(width, below + valuePlaceable.height) {
                titlePlaceable.placeRelative(0, 0)
                valuePlaceable.placeRelative(0, below)
            }
        }
    }
}

@Composable
private fun RowTexts(
    title: String,
    hint: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(title, style = AppTheme.type.bodyLg, color = AppColors.onSurface)
        if (hint != null) Text(hint, style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
    }
}

/** Row with a switch (`switch`); the whole row toggles it. */
@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    hint: String? = null,
) {
    GroupRow(Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)) {
        RowTexts(title, hint, Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors =
                SwitchDefaults.colors(
                    checkedTrackColor = AppColors.primary,
                    checkedThumbColor = AppColors.onPrimary,
                    checkedBorderColor = AppColors.primary,
                    uncheckedTrackColor = AppColors.outlineVariant,
                    uncheckedThumbColor = AppColors.onSurfaceVariant,
                    uncheckedBorderColor = AppColors.outlineVariant,
                ),
        )
    }
}

/** Row with a title, its value and a slider under them (`slider`). */
@Composable
internal fun SliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = AppTheme.type.bodyLg, color = AppColors.onSurface, modifier = Modifier.weight(1f))
            Text(valueText, style = AppTheme.type.bodyLg, color = AppColors.onSurface)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            enabled = enabled,
            colors =
                SliderDefaults.colors(
                    thumbColor = AppColors.primary,
                    activeTrackColor = AppColors.primary,
                    inactiveTrackColor = AppColors.outlineVariant,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
        )
    }
}

/** Row that opens something else, with a chevron. */
@Composable
internal fun NavigationRow(
    title: String,
    onClick: () -> Unit,
    value: String? = null,
) {
    GroupRow(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        if (value == null) {
            Text(title, style = AppTheme.type.bodyLg, color = AppColors.onSurface, modifier = Modifier.weight(1f))
        } else {
            TitleAndValue(
                title = { Text(title, style = AppTheme.type.bodyLg, color = AppColors.onSurface) },
                value = { Text(value, style = AppTheme.type.bodyLg, color = AppColors.onSurfaceVariant) },
                modifier = Modifier.weight(1f),
            )
        }
        Chevron(ChevronDirection.RIGHT)
    }
}

/** Main action (`button-primary-large`, or `button-primary` when not [large]). */
@Composable
internal fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    large: Boolean = true,
) {
    val shape = RoundedCornerShape(if (large) AppRadii.lg else AppRadii.md)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentSizes[if (large) "button-primary-large.height" else "button-primary.height"])
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(shape)
            .background(AppColors.primary)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = AppSpacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = if (large) AppTheme.type.titleMd else AppTheme.type.labelLg,
            color = AppColors.onPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

/** Secondary action (`button-secondary`). */
@Composable
internal fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadii.md)
    Box(
        modifier
            .heightIn(min = AppComponentSizes["button-primary-large.height"])
            .clip(shape)
            .background(AppColors["secondary-container"])
            .border(1.dp, AppColors.outlineVariant, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = AppSpacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = AppTheme.type.labelLg, color = AppColors.onSurface, textAlign = TextAlign.Center)
    }
}

/** Big entry of the main menu (`list-row`): a brass accent for the main one. */
@Composable
internal fun MenuEntry(
    text: String,
    onClick: () -> Unit,
    accent: Boolean = false,
) {
    val shape = RoundedCornerShape(AppRadii.lg)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (accent) AppColors.surfaceContainerHigh else AppColors.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = AppComponentSizes["list-row.height"] + AppSpacing.md)
            .padding(horizontal = AppSpacing.xl),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = AppTheme.type.titleMd,
            color = if (accent) AppColors.onSurface else AppColors.onSurface,
            modifier = Modifier.weight(1f),
        )
        Chevron(ChevronDirection.RIGHT, color = if (accent) AppColors.primary else AppColors.onSurfaceVariant)
    }
}

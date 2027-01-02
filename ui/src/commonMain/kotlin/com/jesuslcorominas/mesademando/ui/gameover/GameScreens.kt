package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.ui.components.PrimaryButton
import com.jesuslcorominas.mesademando.ui.components.SecondaryButton
import com.jesuslcorominas.mesademando.ui.navigation.BackInterceptor
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.content_language
import com.jesuslcorominas.mesademando.ui.resources.game_over_defeat
import com.jesuslcorominas.mesademando.ui.resources.game_over_draw
import com.jesuslcorominas.mesademando.ui.resources.game_over_more
import com.jesuslcorominas.mesademando.ui.resources.game_over_victory
import com.jesuslcorominas.mesademando.ui.resources.menu
import com.jesuslcorominas.mesademando.ui.resources.menu_new_game
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import org.jetbrains.compose.resources.stringResource

/** End of the game: the news of how it ended, and the facts behind them on demand ([GameOverDetails]). */
@Composable
internal fun GameOverScreen(
    session: GameSession,
    finalState: GameState,
    takenLastTurn: List<CityId>,
    endings: Endings?,
    onNewGame: () -> Unit,
    onMenu: () -> Unit,
) {
    val report =
        remember(session, finalState, takenLastTurn, endings) {
            GameOverReport.of(session, finalState, takenLastTurn, endings)
        }
    var details by remember { mutableStateOf(false) }
    val more = remember { FocusRequester() }
    val scroll = rememberScrollState()

    fun close() {
        details = false
        // Back to where the person was, for a keyboard or a screen reader.
        more.requestFocus()
    }
    // Whoever gets the key or the gesture, the dialog or the app, back closes the details first.
    BackInterceptor(enabled = details, onBack = ::close)
    MenuFrame {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier
                    .weight(1f)
                    .moreBelow(scroll)
                    .verticalScroll(scroll)
                    .padding(horizontal = AppSpacing.md)
                    .padding(top = AppSpacing.md),
            ) { NewspaperFront(report) }
            Column(
                Modifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                SideBySide(AppSpacing.sm) {
                    SecondaryButton(
                        stringResource(Res.string.game_over_more),
                        onClick = { details = true },
                        modifier = Modifier.focusRequester(more),
                    )
                    SecondaryButton(stringResource(Res.string.menu), onMenu)
                }
                PrimaryButton(stringResource(Res.string.menu_new_game), onNewGame)
            }
        }
    }
    if (details) GameOverDetails(report, ::close)
}

/** The [content] in a row of equal parts, or one under the other when some of it would not fit in one line. */
@Composable
private fun SideBySide(
    gap: Dp,
    content: @Composable () -> Unit,
) = Layout(content) { measurables, constraints ->
    val space = gap.roundToPx()
    val part = (constraints.maxWidth - space * (measurables.size - 1)) / measurables.size
    val inRow = measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= part }
    val width = if (inRow) part else constraints.maxWidth
    val placed = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
    val height = if (inRow) placed.maxOf { it.height } else placed.sumOf { it.height } + space * (placed.size - 1)
    layout(constraints.maxWidth, height) {
        var at = 0
        for (one in placed) {
            if (inRow) one.placeRelative(at, 0) else one.placeRelative(0, at)
            at += space + if (inRow) one.width else one.height
        }
    }
}

/** While [scroll] has more below, the end of what is seen fades into the background, with an arrow down. */
private fun Modifier.moreBelow(scroll: ScrollState): Modifier =
    drawWithContent {
        drawContent()
        if (!scroll.canScrollForward) return@drawWithContent
        val top = size.height - FADE_HEIGHT.toPx()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.7f to AppColors.background,
                startY = top,
                endY = size.height,
            ),
            topLeft = Offset(0f, top),
        )
        val tip = Offset(center.x, size.height - 6.dp.toPx())
        for (side in listOf(-1, 1)) {
            drawLine(
                AppColors.onSurface,
                tip + Offset(side * 8.dp.toPx(), -6.dp.toPx()),
                tip,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }

private val FADE_HEIGHT = 56.dp

@Composable
internal fun outcomeText(outcome: Outcome): String =
    stringResource(
        when (outcome) {
            Outcome.VICTORY -> Res.string.game_over_victory
            Outcome.DEFEAT -> Res.string.game_over_defeat
            Outcome.DRAW -> Res.string.game_over_draw
        },
    )

/** [story] in the language of the interface. */
@Composable
internal fun storyText(story: Story): EndingStory =
    when (story) {
        is Story.General -> EndingStory(stringResource(story.headline), stringResource(story.body))
        is Story.Written -> story.texts.inLanguage(stringResource(Res.string.content_language))
    }

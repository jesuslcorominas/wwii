package com.jesuslcorominas.mesademando.ui.gameover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.ui.components.phraseText
import com.jesuslcorominas.mesademando.ui.components.sideNames
import com.jesuslcorominas.mesademando.ui.game.hud.periodText
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.newspaper_edition
import com.jesuslcorominas.mesademando.ui.resources.newspaper_headline
import com.jesuslcorominas.mesademando.ui.resources.newspaper_name
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import com.jesuslcorominas.mesademando.ui.theme.PaperColors
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

/** The letters of the front page, in one place: its name and its headline share the family of a printed paper. */
private object NewspaperType {
    private val printed: TextStyle
        @Composable get() =
            TextStyle(
                fontFamily = FontFamily(Font(Res.font.newspaper_headline, FontWeight.ExtraBold)),
                fontWeight = FontWeight.ExtraBold,
            )

    val name: TextStyle
        @Composable get() = AppTheme.type.headlineLg.merge(printed)

    val headline: TextStyle
        @Composable get() = AppTheme.type.headlineMd.merge(printed)
}

/** The end of the game as the front page of a newspaper: a printed sheet, the same in any theme. */
@Composable
internal fun NewspaperFront(
    report: GameOverReport,
    modifier: Modifier = Modifier,
) {
    val story = storyText(report.story)
    Column(
        modifier
            .fillMaxWidth()
            .background(
                PaperColors.paper,
            ).padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        FittedLine(stringResource(Res.string.newspaper_name), NewspaperType.name, NAME_SIZE)
        DateLine(report)
        FittedLine(
            outcomeText(report.outcome).uppercase(),
            AppTheme.type.displayLg,
            OUTCOME_SIZE,
            Modifier.capitals().semantics { heading() },
        )
        if (report.namesWinners) Ink(sideNames(report.winners), AppTheme.type.titleLg)
        Ink(story.headline, NewspaperType.headline)
        NewspaperPicture(report.picture)
        Ink(story.body, AppTheme.type.bodyLg)
        Briefs(report)
    }
}

/** «Edición extraordinaria» and when it ended, between a rule and a double one. */
@Composable
private fun DateLine(report: GameOverReport) {
    Column(Modifier.fillMaxWidth()) {
        Rule()
        Row(
            Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.newspaper_edition),
                style = AppTheme.type.labelMd,
                color = PaperColors.fadedInk,
                modifier = Modifier.weight(1f),
            )
            report.period?.let {
                Text(periodText(it), style = AppTheme.type.labelMd, color = PaperColors.fadedInk)
            }
        }
        Rule()
        Rule(Modifier.padding(top = 2.dp))
    }
}

/** What else the front page tells: two columns with a rule between them, or the whole width for a single one. */
@Composable
private fun Briefs(report: GameOverReport) {
    if (report.briefs.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Rule()
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            report.briefs.forEachIndexed { index, brief ->
                if (index > 0) VerticalDivider(Modifier.fillMaxHeight(), 1.dp, PaperColors.ink)
                Ink(
                    phraseText(brief),
                    AppTheme.type.bodySm,
                    Modifier.weight(1f),
                    align = if (report.briefs.size > 1) TextAlign.Start else TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Rule(modifier: Modifier = Modifier) = HorizontalDivider(modifier, 1.dp, PaperColors.ink)

@Composable
private fun Ink(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Center,
) = Text(text, modifier, style = style, color = PaperColors.ink, textAlign = align)

/** [text] in one line across the sheet, as large as it fits up to [largest]. */
@Composable
private fun FittedLine(
    text: String,
    style: TextStyle,
    largest: TextUnit,
    modifier: Modifier = Modifier,
) = Text(
    text,
    modifier.fillMaxWidth(),
    style = style,
    color = PaperColors.ink,
    textAlign = TextAlign.Center,
    maxLines = 1,
    softWrap = false,
    autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = largest, stepSize = 1.sp),
)

/** Takes off a line in capitals the room of the letters that go above and below them. */
private fun Modifier.capitals(): Modifier =
    layout { measurable, constraints ->
        val line = measurable.measure(constraints)
        val spare = (line.height * SPARE).toInt()
        layout(line.width, line.height - spare * 2) { line.place(0, -spare) }
    }

private const val SPARE = 0.13f
private val NAME_SIZE = 44.sp
private val OUTCOME_SIZE = 104.sp

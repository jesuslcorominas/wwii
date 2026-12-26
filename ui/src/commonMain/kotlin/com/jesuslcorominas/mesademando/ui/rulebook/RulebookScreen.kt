package com.jesuslcorominas.mesademando.ui.rulebook

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.components.Chevron
import com.jesuslcorominas.mesademando.ui.components.ChevronDirection
import com.jesuslcorominas.mesademando.ui.components.GroupRow
import com.jesuslcorominas.mesademando.ui.components.Hint
import com.jesuslcorominas.mesademando.ui.components.RowDivider
import com.jesuslcorominas.mesademando.ui.components.RowGroup
import com.jesuslcorominas.mesademando.ui.components.ScreenHeader
import com.jesuslcorominas.mesademando.ui.components.SectionLabel
import com.jesuslcorominas.mesademando.ui.components.Segmented
import com.jesuslcorominas.mesademando.ui.components.joinedList
import com.jesuslcorominas.mesademando.ui.components.joinedNames
import com.jesuslcorominas.mesademando.ui.components.ofSides
import com.jesuslcorominas.mesademando.ui.components.sideNames
import com.jesuslcorominas.mesademando.ui.navigation.BackInterceptor
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.rb_differences_hint
import com.jesuslcorominas.mesademando.ui.resources.rb_section_chapters
import com.jesuslcorominas.mesademando.ui.resources.rb_section_rules
import com.jesuslcorominas.mesademando.ui.resources.rb_title
import com.jesuslcorominas.mesademando.ui.resources.rb_varies
import com.jesuslcorominas.mesademando.ui.resources.tut_screen_title
import com.jesuslcorominas.mesademando.ui.settings.LocalSettings
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import com.jesuslcorominas.mesademando.ui.tutorial.Tutorial
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialEntryCard
import com.jesuslcorominas.mesademando.ui.tutorial.TutorialScript
import org.jetbrains.compose.resources.stringResource

/**
 * «Rules and tutorial» from the main menu (mock `Tutorial`): the card that starts the [tutorial] where it was left
 * ([onStartTutorial]) or from its first step ([onRestartTutorial]), when there is one, then the presets of
 * [campaign] to choose from and the chapters of the chosen one, with the sections that change between presets
 * marked.
 */
@Composable
internal fun RulebookScreen(
    campaign: PlayableSetup,
    onBack: () -> Unit,
    tutorial: Tutorial? = null,
    onStartTutorial: (Tutorial) -> Unit = {},
    onRestartTutorial: (Tutorial) -> Unit = {},
) {
    var presetId by remember(campaign) { mutableStateOf(campaign.presets.first().id) }
    val source =
        RulebookSource(
            config = campaign.preset(presetId).config,
            presets = campaign.presets.map { it.config },
            map = campaign.map,
            catalog = campaign.catalog,
            setup = campaign.setup,
        )
    val chapters = remember(campaign, presetId) { Rulebook.chapters(source) }
    val settings by LocalSettings.current.settings.collectAsState()
    MenuFrame {
        Rulebook(chapters, onBack, title = stringResource(Res.string.tut_screen_title)) {
            tutorial?.let {
                TutorialEntryCard(
                    scenario = it.setup.setup.name,
                    steps = TutorialScript.steps.size,
                    furthest = settings.tutorialFurthestStep,
                    completed = settings.tutorialCompleted,
                    onClick = { onStartTutorial(it) },
                    onRestart = { onRestartTutorial(it) },
                )
            }
            if (campaign.presets.size > 1) {
                SectionLabel(stringResource(Res.string.rb_section_rules))
                Segmented(campaign.presets.map { it.id to it.name }, presetId, { presetId = it })
                Hint(stringResource(Res.string.rb_differences_hint))
            }
        }
    }
}

/**
 * The list of [chapters] and, once one is opened, its sections; «back» goes from a chapter to the list and
 * from the list through [onBack]. [title] heads the list and [header] goes above it (the preset selector, or
 * what the rules are). [opened] is the chapter shown first, if any.
 */
@Composable
internal fun Rulebook(
    chapters: List<RuleChapter>,
    onBack: () -> Unit,
    opened: ChapterId? = null,
    title: String = stringResource(Res.string.rb_title),
    header: @Composable ColumnScope.() -> Unit = {},
) {
    var chapter by remember(opened) { mutableStateOf(opened) }
    BackInterceptor(enabled = chapter != null) { chapter = null }
    val shown = chapters.firstOrNull { it.id == chapter }
    // A scroll position per page, so a chapter always opens at its top.
    key(shown?.id) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xxl),
        ) {
            if (shown == null) {
                ScreenHeader(title, onBack)
                header()
                SectionLabel(stringResource(Res.string.rb_section_chapters))
                ChapterList(chapters) { chapter = it }
            } else {
                ScreenHeader(stringResource(shown.id.title), onBack = { chapter = null })
                shown.sections.forEach { SectionText(it) }
            }
            Spacer(Modifier.height(AppSpacing.xxxl))
        }
    }
}

@Composable
private fun ChapterList(
    chapters: List<RuleChapter>,
    onOpen: (ChapterId) -> Unit,
) {
    val varies = stringResource(Res.string.rb_varies)
    RowGroup {
        chapters.forEachIndexed { index, chapter ->
            if (index > 0) RowDivider()
            GroupRow(Modifier.clickable(role = Role.Button) { onOpen(chapter.id) }) {
                Text(
                    "${index + 1}",
                    style = AppTheme.type.titleMd,
                    color = AppColors.primary,
                    modifier = Modifier.width(AppSpacing.xxl),
                )
                Column(Modifier.weight(1f)) {
                    Text(stringResource(chapter.id.title), style = AppTheme.type.bodyLg, color = AppColors.onSurface)
                    if (chapter.varies) Text(varies, style = AppTheme.type.bodySm, color = AppColors.primary)
                }
                Chevron(ChevronDirection.RIGHT)
            }
        }
    }
}

/** One section: its text and, if it changes between presets, the mark of a difference beside it. */
@Composable
private fun SectionText(section: RuleSection) {
    val text = sectionText(section)
    Row(Modifier.fillMaxWidth().padding(top = AppSpacing.md), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = AppSpacing.xxs)
                .width(3.dp)
                .height(if (section.varies) AppSpacing.xxl else 0.dp)
                .clip(RoundedCornerShape(AppRadii.sm))
                .background(AppColors.primary),
        )
        Spacer(Modifier.width(if (section.varies) AppSpacing.sm else 0.dp))
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
            if (section.varies) {
                Text(
                    stringResource(Res.string.rb_varies).uppercase(),
                    style = AppTheme.type.labelSm,
                    color = AppColors.primary,
                )
            }
            Text(text, style = AppTheme.type.bodyLg, color = AppColors.onSurface)
        }
    }
}

/** The text of [section] with its values written out in the language of the interface. */
@Composable
internal fun sectionText(section: RuleSection): String {
    val args: List<Any> =
        section.args.map { arg ->
            when (arg) {
                is RuleArg.Number -> arg.value
                is RuleArg.Name -> arg.value
                is RuleArg.Sides -> sideNames(arg.sides)
                is RuleArg.OfSides -> ofSides(arg.sides)
                is RuleArg.Values -> joinedList(arg.values.map { it.toString() })
                is RuleArg.Names -> joinedNames(arg.names)
            }
        }
    return stringResource(section.text, *args.toTypedArray())
}

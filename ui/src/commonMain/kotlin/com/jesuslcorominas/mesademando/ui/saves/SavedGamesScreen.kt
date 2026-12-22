package com.jesuslcorominas.mesademando.ui.saves

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import com.jesuslcorominas.mesademando.ui.components.GroupRow
import com.jesuslcorominas.mesademando.ui.components.Hint
import com.jesuslcorominas.mesademando.ui.components.RowDivider
import com.jesuslcorominas.mesademando.ui.components.RowGroup
import com.jesuslcorominas.mesademando.ui.components.ScreenHeader
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.cancel
import com.jesuslcorominas.mesademando.ui.resources.save_delete
import com.jesuslcorominas.mesademando.ui.resources.save_delete_text
import com.jesuslcorominas.mesademando.ui.resources.save_delete_title
import com.jesuslcorominas.mesademando.ui.resources.save_unloadable
import com.jesuslcorominas.mesademando.ui.resources.saved_games_empty
import com.jesuslcorominas.mesademando.ui.resources.saved_games_title
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The saved games of the device (no mock: the style of the menus), the most recent first. Tapping a game
 * loads it; each row can be deleted after a confirmation. Games that cannot be loaded show why, dimmed,
 * and can only be deleted. [entries] is null while the list is read.
 */
@Composable
internal fun SavedGamesScreen(
    entries: List<SaveEntry>?,
    now: Long,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
) {
    var deleting by remember { mutableStateOf<String?>(null) }
    MenuFrame {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xxl),
        ) {
            ScreenHeader(stringResource(Res.string.saved_games_title), onBack)
            when {
                entries == null ->
                    Box(Modifier.padding(AppSpacing.xxl).align(Alignment.CenterHorizontally)) {
                        CircularProgressIndicator(color = AppColors.primary)
                    }
                entries.isEmpty() -> Hint(stringResource(Res.string.saved_games_empty))
                else ->
                    RowGroup(Modifier.padding(top = AppSpacing.md)) {
                        entries.forEachIndexed { index, entry ->
                            if (index > 0) RowDivider()
                            SavedGameRow(entry, now, onOpen = { onOpen(entry.id) }, onDelete = { deleting = entry.id })
                        }
                    }
            }
            Spacer(Modifier.height(AppSpacing.xxxl))
        }
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(Res.string.save_delete_title)) },
            text = { Text(stringResource(Res.string.save_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    onDelete(id)
                }) { Text(stringResource(Res.string.save_delete), color = AppColors["error"]) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(Res.string.cancel)) }
            },
            containerColor = AppColors.surfaceContainerHigh,
            titleContentColor = AppColors.onSurface,
            textContentColor = AppColors.onSurfaceVariant,
        )
    }
}

@Composable
private fun SavedGameRow(
    entry: SaveEntry,
    now: Long,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val loadable = entry as? SaveEntry.Loadable
    GroupRow(if (loadable != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier) {
        Column(
            Modifier.weight(1f).alpha(if (loadable != null) 1f else UNLOADABLE_ALPHA),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
        ) {
            when (entry) {
                is SaveEntry.Loadable -> {
                    val summary = entry.summary
                    Text(summary.setupName, style = AppTheme.type.titleMd, color = AppColors.onSurface)
                    Line(summaryFacts(summary))
                    Line(summaryYourSides(summary))
                    Line(savedAgoText(SavedAgo.of(now, summary.savedAt)))
                }
                is SaveEntry.Unloadable -> {
                    Text(
                        stringResource(Res.string.save_unloadable),
                        style = AppTheme.type.titleMd,
                        color = AppColors.onSurface,
                    )
                    Line(problemText(entry.problem))
                    entry.savedAt?.let { Line(savedAgoText(SavedAgo.of(now, it))) }
                }
            }
        }
        TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = AppSpacing.touchTarget)) {
            Text(stringResource(Res.string.save_delete), color = AppColors["error"])
        }
    }
}

@Composable
private fun Line(text: String) {
    Text(text, style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
}

private const val UNLOADABLE_ALPHA = 0.6f

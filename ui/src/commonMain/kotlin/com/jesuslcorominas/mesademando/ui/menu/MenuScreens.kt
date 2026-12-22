package com.jesuslcorominas.mesademando.ui.menu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.ui.APP_VERSION
import com.jesuslcorominas.mesademando.ui.components.Chevron
import com.jesuslcorominas.mesademando.ui.components.ChevronDirection
import com.jesuslcorominas.mesademando.ui.components.Hint
import com.jesuslcorominas.mesademando.ui.components.MenuEntry
import com.jesuslcorominas.mesademando.ui.components.PrimaryButton
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.app_name
import com.jesuslcorominas.mesademando.ui.resources.app_subtitle
import com.jesuslcorominas.mesademando.ui.resources.app_version
import com.jesuslcorominas.mesademando.ui.resources.app_working_title
import com.jesuslcorominas.mesademando.ui.resources.load_error
import com.jesuslcorominas.mesademando.ui.resources.loading
import com.jesuslcorominas.mesademando.ui.resources.menu_continue
import com.jesuslcorominas.mesademando.ui.resources.menu_load_game
import com.jesuslcorominas.mesademando.ui.resources.menu_new_game
import com.jesuslcorominas.mesademando.ui.resources.menu_settings
import com.jesuslcorominas.mesademando.ui.resources.retry
import com.jesuslcorominas.mesademando.ui.resources.tut_menu_entry
import com.jesuslcorominas.mesademando.ui.saves.SaveSummary
import com.jesuslcorominas.mesademando.ui.saves.SavedAgo
import com.jesuslcorominas.mesademando.ui.saves.savedAgoText
import com.jesuslcorominas.mesademando.ui.saves.summaryFacts
import com.jesuslcorominas.mesademando.ui.saves.summaryYourSides
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppRadii
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.math.cos
import kotlin.math.sin

/** Pointy-top hexagon centred in [center] with circumradius [radius]. */
private fun hexagon(
    center: Offset,
    radius: Float,
): Path =
    Path().apply {
        for (corner in 0 until 6) {
            val angle = (60.0 * corner - 90.0) * kotlin.math.PI / 180.0
            val point = Offset(center.x + radius * cos(angle).toFloat(), center.y + radius * sin(angle).toFloat())
            if (corner == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
        }
        close()
    }

/** The provisional mark of the game: the name inside a brass hexagon (mock `Splash`). */
@Composable
private fun GameMark(modifier: Modifier = Modifier) {
    Box(modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.minDimension / 2
            drawPath(hexagon(center, radius * 0.97f), AppColors.primary, style = Stroke(width = radius * 0.06f))
            drawPath(hexagon(center, radius * 0.78f), AppColors["primary-container"])
        }
        Text(
            stringResource(Res.string.app_name),
            style = AppTheme.type.headlineLg,
            color = AppColors["on-primary-container"],
        )
    }
}

/**
 * Splash while the settings and the game data load (mock `Splash`). Shows the error and a retry if the
 * data could not be read.
 */
@Composable
internal fun SplashScreen(
    failed: Boolean,
    onRetry: () -> Unit,
) {
    val loading = stringResource(Res.string.loading)
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(AppSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        GameMark(Modifier.semantics { if (!failed) contentDescription = loading })
        if (failed) {
            Hint(stringResource(Res.string.load_error), color = AppColors["error"])
            Spacer(Modifier.height(AppSpacing.lg))
            PrimaryButton(
                stringResource(Res.string.retry),
                onRetry,
                large = false,
                modifier = Modifier.padding(horizontal = AppSpacing.xxxl),
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(Res.string.app_working_title),
            style = AppTheme.type.bodyMd,
            color = AppColors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Main menu (mock `Main`): only the entries that work today. «Continue» shows the last saved game that can
 * be loaded ([continueGame]) and «Load game» the list, both only when there are saved games
 * ([hasSavedGames]). «Rules and tutorial» opens the rulebook with the tutorial card ([onRules], once the game
 * data are read). Online games and scenarios appear with their issues.
 */
@Composable
internal fun MainMenuScreen(
    onNewGame: () -> Unit,
    onSettings: () -> Unit,
    continueGame: SaveSummary? = null,
    hasSavedGames: Boolean = false,
    now: Long = 0,
    onContinue: (String) -> Unit = {},
    onLoadGame: () -> Unit = {},
    onRules: (() -> Unit)? = null,
) {
    MenuFrame {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.lg),
        ) {
            Spacer(Modifier.height(AppSpacing.xxxl * 3))
            Text(
                stringResource(Res.string.app_working_title).uppercase(),
                style = AppTheme.type.labelSm,
                color = AppColors.onSurfaceVariant,
            )
            Text(stringResource(Res.string.app_name), style = AppTheme.type.displayLg, color = AppColors.onSurface)
            Text(
                stringResource(Res.string.app_subtitle),
                style = AppTheme.type.bodyLg,
                color = AppColors.onSurfaceVariant,
            )
            Spacer(Modifier.height(AppSpacing.xxxl))
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                continueGame?.let { ContinueCard(it, now, onClick = { onContinue(it.id) }) }
                MenuEntry(stringResource(Res.string.menu_new_game), onNewGame, accent = continueGame == null)
                if (hasSavedGames) MenuEntry(stringResource(Res.string.menu_load_game), onLoadGame)
                onRules?.let { MenuEntry(stringResource(Res.string.tut_menu_entry), it) }
                MenuEntry(stringResource(Res.string.menu_settings), onSettings)
            }
            Spacer(Modifier.weight(1f).height(AppSpacing.xxxl))
            Row(Modifier.fillMaxWidth().padding(top = AppSpacing.xxxl)) {
                Text(
                    stringResource(Res.string.app_version, APP_VERSION),
                    style = AppTheme.type.bodySm,
                    color = AppColors.onSurfaceVariant,
                )
            }
        }
    }
}

/** «Continue» card of the main menu (mock `Main`): the last saved game, when and where it was left. */
@Composable
private fun ContinueCard(
    summary: SaveSummary,
    now: Long,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(AppRadii.lg)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.surfaceContainerHigh)
            .border(1.dp, AppColors.primary, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(AppSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.menu_continue).uppercase(),
                style = AppTheme.type.labelSm,
                color = AppColors.primary,
                modifier = Modifier.weight(1f),
            )
            Text(
                savedAgoText(SavedAgo.of(now, summary.savedAt)),
                style = AppTheme.type.bodySm,
                color = AppColors.onSurfaceVariant,
            )
        }
        Text(summary.setupName, style = AppTheme.type.titleMd, color = AppColors.onSurface)
        Text(summaryFacts(summary), style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                summaryYourSides(summary),
                style = AppTheme.type.bodySm,
                color = AppColors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Chevron(ChevronDirection.RIGHT, color = AppColors.primary)
        }
    }
}

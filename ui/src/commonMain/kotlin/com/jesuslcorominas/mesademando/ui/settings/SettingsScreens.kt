package com.jesuslcorominas.mesademando.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.jesuslcorominas.mesademando.ui.APP_VERSION
import com.jesuslcorominas.mesademando.ui.components.Chevron
import com.jesuslcorominas.mesademando.ui.components.ChevronDirection
import com.jesuslcorominas.mesademando.ui.components.GroupRow
import com.jesuslcorominas.mesademando.ui.components.Hint
import com.jesuslcorominas.mesademando.ui.components.NavigationRow
import com.jesuslcorominas.mesademando.ui.components.RowDivider
import com.jesuslcorominas.mesademando.ui.components.RowGroup
import com.jesuslcorominas.mesademando.ui.components.ScreenHeader
import com.jesuslcorominas.mesademando.ui.components.SectionLabel
import com.jesuslcorominas.mesademando.ui.components.Segmented
import com.jesuslcorominas.mesademando.ui.components.SliderRow
import com.jesuslcorominas.mesademando.ui.components.SwitchRow
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.animations_fast
import com.jesuslcorominas.mesademando.ui.resources.animations_full
import com.jesuslcorominas.mesademando.ui.resources.animations_none
import com.jesuslcorominas.mesademando.ui.resources.app_version
import com.jesuslcorominas.mesademando.ui.resources.confirm_phase_with_pending
import com.jesuslcorominas.mesademando.ui.resources.confirm_phase_with_pending_hint
import com.jesuslcorominas.mesademando.ui.resources.confirm_phase_with_unplaced
import com.jesuslcorominas.mesademando.ui.resources.confirm_phase_with_unplaced_hint
import com.jesuslcorominas.mesademando.ui.resources.credits
import com.jesuslcorominas.mesademando.ui.resources.credits_font_license
import com.jesuslcorominas.mesademando.ui.resources.credits_fonts
import com.jesuslcorominas.mesademando.ui.resources.credits_geography
import com.jesuslcorominas.mesademando.ui.resources.credits_geography_source
import com.jesuslcorominas.mesademando.ui.resources.credits_hide_license
import com.jesuslcorominas.mesademando.ui.resources.credits_libraries
import com.jesuslcorominas.mesademando.ui.resources.credits_library_count
import com.jesuslcorominas.mesademando.ui.resources.credits_platform_android
import com.jesuslcorominas.mesademando.ui.resources.credits_platform_desktop
import com.jesuslcorominas.mesademando.ui.resources.credits_platform_ios
import com.jesuslcorominas.mesademando.ui.resources.credits_platform_web
import com.jesuslcorominas.mesademando.ui.resources.credits_show_license
import com.jesuslcorominas.mesademando.ui.resources.credits_title
import com.jesuslcorominas.mesademando.ui.resources.language_english
import com.jesuslcorominas.mesademando.ui.resources.language_spanish
import com.jesuslcorominas.mesademando.ui.resources.language_system
import com.jesuslcorominas.mesademando.ui.resources.music
import com.jesuslcorominas.mesademando.ui.resources.pace_hint
import com.jesuslcorominas.mesademando.ui.resources.percent
import com.jesuslcorominas.mesademando.ui.resources.privacy_policy
import com.jesuslcorominas.mesademando.ui.resources.privacy_policy_open_failed
import com.jesuslcorominas.mesademando.ui.resources.section_accessibility
import com.jesuslcorominas.mesademando.ui.resources.section_animations
import com.jesuslcorominas.mesademando.ui.resources.section_app
import com.jesuslcorominas.mesademando.ui.resources.section_game
import com.jesuslcorominas.mesademando.ui.resources.section_language
import com.jesuslcorominas.mesademando.ui.resources.section_other_turn
import com.jesuslcorominas.mesademando.ui.resources.section_sound
import com.jesuslcorominas.mesademando.ui.resources.settings_title
import com.jesuslcorominas.mesademando.ui.resources.side_hatching
import com.jesuslcorominas.mesademando.ui.resources.side_hatching_hint
import com.jesuslcorominas.mesademando.ui.resources.sound_effects
import com.jesuslcorominas.mesademando.ui.resources.sound_pending
import com.jesuslcorominas.mesademando.ui.resources.text_size
import com.jesuslcorominas.mesademando.ui.resources.vibration
import com.jesuslcorominas.mesademando.ui.resources.vibration_hint
import com.jesuslcorominas.mesademando.ui.resources.volume
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppSpacing
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings (mock `Ajustes`); every change is saved at once. With [privacyPolicyUrl], a row opens that page in the
 * browser; if it cannot, the address is shown to copy it.
 */
@Composable
internal fun SettingsScreen(
    onBack: () -> Unit,
    onCredits: () -> Unit,
    privacyPolicyUrl: String?,
) {
    val repository = LocalSettings.current
    val settings by repository.settings.collectAsState()
    val update = repository::update
    val uriHandler = LocalUriHandler.current
    var policyFailed by remember { mutableStateOf(false) }
    MenuFrame {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xxl),
        ) {
            ScreenHeader(stringResource(Res.string.settings_title), onBack)

            SectionLabel(stringResource(Res.string.section_sound))
            RowGroup {
                SwitchRow(stringResource(Res.string.sound_effects), settings.soundEffects, { on ->
                    update {
                        it.copy(soundEffects = on)
                    }
                })
                RowDivider()
                SliderRow(
                    title = stringResource(Res.string.volume),
                    valueText = stringResource(Res.string.percent, settings.volume),
                    value = settings.volume.toFloat(),
                    range = AppSettings.VOLUME_RANGE.first.toFloat()..AppSettings.VOLUME_RANGE.last.toFloat(),
                    steps = 0,
                    enabled = settings.soundEffects,
                    onValueChange = { value -> update { it.copy(volume = AppSettings.volumeOf(value)) } },
                )
                RowDivider()
                SwitchRow(stringResource(Res.string.music), settings.music, { on -> update { it.copy(music = on) } })
                if (platformHasVibration) {
                    RowDivider()
                    SwitchRow(
                        stringResource(Res.string.vibration),
                        settings.vibration,
                        { on -> update { it.copy(vibration = on) } },
                        hint = stringResource(Res.string.vibration_hint),
                    )
                }
            }
            Hint(stringResource(Res.string.sound_pending))

            SectionLabel(stringResource(Res.string.section_animations))
            Segmented(
                listOf(
                    AnimationLevel.FULL to stringResource(Res.string.animations_full),
                    AnimationLevel.FAST to stringResource(Res.string.animations_fast),
                    AnimationLevel.NONE to stringResource(Res.string.animations_none),
                ),
                settings.animations,
                { level -> update { it.copy(animations = level) } },
            )

            SectionLabel(stringResource(Res.string.section_other_turn))
            OtherTurnPaceSegmented(settings.otherTurnPace) { pace -> update { it.copy(otherTurnPace = pace) } }
            Hint(stringResource(Res.string.pace_hint))

            SectionLabel(stringResource(Res.string.section_language))
            Segmented(
                listOf(
                    AppLanguage.SYSTEM to stringResource(Res.string.language_system),
                    AppLanguage.SPANISH to stringResource(Res.string.language_spanish),
                    AppLanguage.ENGLISH to stringResource(Res.string.language_english),
                ),
                settings.language,
                { language -> update { it.copy(language = language) } },
            )

            SectionLabel(stringResource(Res.string.section_accessibility))
            RowGroup {
                val range = AppSettings.TEXT_SCALE_RANGE
                SliderRow(
                    title = stringResource(Res.string.text_size),
                    valueText = stringResource(Res.string.percent, settings.textScalePercent),
                    value = settings.textScalePercent.toFloat(),
                    range = range.first.toFloat()..range.last.toFloat(),
                    steps = (range.last - range.first) / AppSettings.TEXT_SCALE_STEP - 1,
                    onValueChange = { value -> update { it.copy(textScalePercent = AppSettings.textScaleOf(value)) } },
                )
                RowDivider()
                SwitchRow(
                    stringResource(Res.string.side_hatching),
                    settings.sideHatching,
                    { on -> update { it.copy(sideHatching = on) } },
                    hint = stringResource(Res.string.side_hatching_hint),
                )
            }

            SectionLabel(stringResource(Res.string.section_game))
            RowGroup {
                SwitchRow(
                    stringResource(Res.string.confirm_phase_with_pending),
                    settings.confirmPhaseWithPending,
                    { on -> update { it.copy(confirmPhaseWithPending = on) } },
                    hint = stringResource(Res.string.confirm_phase_with_pending_hint),
                )
                RowDivider()
                SwitchRow(
                    stringResource(Res.string.confirm_phase_with_unplaced),
                    settings.confirmPhaseWithUnplaced,
                    { on -> update { it.copy(confirmPhaseWithUnplaced = on) } },
                    hint = stringResource(Res.string.confirm_phase_with_unplaced_hint),
                )
            }

            SectionLabel(stringResource(Res.string.section_app))
            RowGroup {
                NavigationRow(
                    stringResource(Res.string.credits),
                    onCredits,
                    value = stringResource(Res.string.app_version, APP_VERSION),
                )
                if (privacyPolicyUrl != null) {
                    RowDivider()
                    NavigationRow(
                        stringResource(Res.string.privacy_policy),
                        onClick = { policyFailed = !uriHandler.opens(privacyPolicyUrl) },
                    )
                }
            }
            if (privacyPolicyUrl != null && policyFailed) PolicyNotOpened(privacyPolicyUrl)
            Spacer(Modifier.height(AppSpacing.xxxl))
        }
    }
}

/** The address of the policy, to copy it. It appears below the last row, so it scrolls itself into view. */
@Composable
private fun PolicyNotOpened(url: String) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        // The effect runs before the first layout: there is nowhere to scroll to until the next frame.
        withFrameNanos {}
        requester.bringIntoView()
    }
    SelectionContainer(Modifier.bringIntoViewRequester(requester)) {
        Hint(
            stringResource(Res.string.privacy_policy_open_failed, url),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Opens [url] and tells whether it could: without a browser, or when the system refuses, the handler throws. */
private fun UriHandler.opens(url: String): Boolean =
    try {
        openUri(url)
        true
    } catch (_: Exception) {
        false
    }

/** A font the app embeds, with the license file shipped next to it. */
private class FontCredit(
    val name: String,
    val licensePath: String,
)

private val FONT_CREDITS =
    listOf(
        FontCredit("Barlow Condensed", "files/licenses/barlow-condensed-OFL.txt"),
        FontCredit("Inter", "files/licenses/inter-OFL.txt"),
        // A cut of Playfair Display, whose name is reserved for the original.
        FontCredit("Mesa de Mando Titulares", "files/licenses/newspaper-headline-OFL.txt"),
    )

/** Credits and licenses of what the app uses (table of `DESIGN.md`). */
@Composable
internal fun CreditsScreen(onBack: () -> Unit) {
    MenuFrame {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.xxl),
        ) {
            ScreenHeader(stringResource(Res.string.credits_title), onBack)
            SectionLabel(stringResource(Res.string.credits_fonts))
            RowGroup {
                FONT_CREDITS.forEachIndexed { index, font ->
                    if (index > 0) RowDivider()
                    FontCreditRow(font)
                }
            }
            SectionLabel(stringResource(Res.string.credits_geography))
            RowGroup {
                GroupRow {
                    Text(
                        stringResource(Res.string.credits_geography_source),
                        style = AppTheme.type.bodyLg,
                        color = AppColors.onSurface,
                    )
                }
            }
            LibraryCredits()
            Spacer(Modifier.height(AppSpacing.xxxl))
        }
    }
}

@Composable
private fun FontCreditRow(font: FontCredit) {
    var expanded by remember { mutableStateOf(false) }
    var license by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(expanded) {
        if (expanded && license == null) license = Res.readBytes(font.licensePath).decodeToString()
    }
    GroupRow(Modifier.clickable(role = Role.Button) { expanded = !expanded }) {
        Column(Modifier.weight(1f)) {
            Text(font.name, style = AppTheme.type.bodyLg, color = AppColors.onSurface)
            Text(
                stringResource(Res.string.credits_font_license),
                style = AppTheme.type.bodySm,
                color = AppColors.onSurfaceVariant,
            )
            Text(
                stringResource(if (expanded) Res.string.credits_hide_license else Res.string.credits_show_license),
                style = AppTheme.type.labelMd,
                color = AppColors.primary,
            )
        }
        Chevron(if (expanded) ChevronDirection.UP else ChevronDirection.DOWN)
    }
    if (expanded) {
        Text(
            license.orEmpty(),
            style = AppTheme.type.bodySm,
            color = AppColors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        )
    }
}

/** The libraries the app ships, one expandable row per license (generated by the build). */
@Composable
private fun LibraryCredits() {
    var groups by remember { mutableStateOf<List<LibraryLicenses.Group>>(emptyList()) }
    LaunchedEffect(Unit) {
        val text = Res.readBytes(LIBRARY_LICENSES_PATH).decodeToString()
        groups = withContext(Dispatchers.Default) { LibraryLicenses.parse(text).groups() }
    }
    SectionLabel(stringResource(Res.string.credits_libraries))
    if (groups.isEmpty()) return
    RowGroup {
        groups.forEachIndexed { index, group ->
            if (index > 0) RowDivider()
            LicenseGroupRow(group)
        }
    }
}

@Composable
private fun LicenseGroupRow(group: LibraryLicenses.Group) {
    var expanded by remember { mutableStateOf(false) }
    GroupRow(Modifier.clickable(role = Role.Button) { expanded = !expanded }) {
        Column(Modifier.weight(1f)) {
            Text(group.license.name, style = AppTheme.type.bodyLg, color = AppColors.onSurface)
            Text(
                pluralStringResource(Res.plurals.credits_library_count, group.libraries.size, group.libraries.size),
                style = AppTheme.type.bodySm,
                color = AppColors.onSurfaceVariant,
            )
            Text(
                stringResource(if (expanded) Res.string.credits_hide_license else Res.string.credits_show_license),
                style = AppTheme.type.labelMd,
                color = AppColors.primary,
            )
        }
        Chevron(if (expanded) ChevronDirection.UP else ChevronDirection.DOWN)
    }
    if (expanded) {
        // Two libraries can share a name (Annotation, Collections): their coordinates tell them apart.
        val repeated =
            group.libraries
                .groupingBy { it.name }
                .eachCount()
                .filterValues { it > 1 }
                .keys
        Column(Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)) {
            group.libraries.forEach { library ->
                LibraryLine(library, showCoordinates = library.name in repeated)
            }
            Spacer(Modifier.height(AppSpacing.md))
            Text(group.license.content, style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
        }
    }
}

@Composable
private fun LibraryLine(
    library: LibraryLicenses.Library,
    showCoordinates: Boolean,
) {
    val platforms = library.shippedPlatforms.map { stringResource(it.label) }.joinToString(", ")
    val name = if (showCoordinates) "${library.name} (${library.uniqueId})" else library.name
    val title = listOfNotNull(name, library.version).joinToString(" · ")
    Column(Modifier.padding(vertical = AppSpacing.xs)) {
        Text(title, style = AppTheme.type.bodyMd, color = AppColors.onSurface)
        Text(platforms, style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant)
        library.notice?.let { Text(it, style = AppTheme.type.bodySm, color = AppColors.onSurfaceVariant) }
    }
}

private val LibraryPlatform.label
    get() =
        when (this) {
            LibraryPlatform.ANDROID -> Res.string.credits_platform_android
            LibraryPlatform.IOS -> Res.string.credits_platform_ios
            LibraryPlatform.DESKTOP -> Res.string.credits_platform_desktop
            LibraryPlatform.WEB -> Res.string.credits_platform_web
        }

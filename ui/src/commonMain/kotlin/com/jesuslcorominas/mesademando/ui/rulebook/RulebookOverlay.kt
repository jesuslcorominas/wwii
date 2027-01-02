package com.jesuslcorominas.mesademando.ui.rulebook

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.ui.components.Hint
import com.jesuslcorominas.mesademando.ui.components.joinedList
import com.jesuslcorominas.mesademando.ui.components.label
import com.jesuslcorominas.mesademando.ui.gamedata.ResourceGameData
import com.jesuslcorominas.mesademando.ui.navigation.BackInterceptor
import com.jesuslcorominas.mesademando.ui.navigation.MenuFrame
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.rb_game_rules
import com.jesuslcorominas.mesademando.ui.resources.rules_changed
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import org.jetbrains.compose.resources.stringResource

/**
 * Opens the rulebook of the game being played at a chapter: what the help of the board («See rule») calls.
 * Null outside a game, where there is no rulebook to open.
 */
internal val LocalOpenRule = staticCompositionLocalOf<((ChapterId) -> Unit)?> { null }

/**
 * The rulebook over the board, from the game menu or the help of the board: the rules of [session] (with the
 * blocks it took from other presets), compared with the presets of its campaign ([presets], read from the
 * game data when not given). It covers the board without touching it, so closing it leaves the game as it
 * was. «Back» closes the open chapter first and then the rulebook.
 */
@Composable
internal fun BoxScope.RulebookOverlay(
    session: GameSession,
    opened: ChapterId?,
    onClose: () -> Unit,
    presets: List<RulesConfig>? = null,
) {
    val config = session.context.ruleset.config
    val compared by produceState(presets ?: listOf(config), session, presets) {
        if (presets == null) {
            value = runCatching { ResourceGameData.library() }
                .getOrNull()
                ?.setups
                ?.firstOrNull { it.setup.id == session.context.setup.id }
                ?.presets
                ?.map { it.config }
                ?: listOf(config)
        }
    }
    val chapters =
        remember(session, compared) {
            Rulebook.chapters(
                RulebookSource(config, compared, session.context.map, session.context.catalog, session.context.setup),
            )
        }
    // Registered before the chapters, so an open chapter takes «back» first.
    BackInterceptor(onBack = onClose)
    Box(
        Modifier
            .matchParentSize()
            .background(AppColors.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        MenuFrame(lockPortrait = false) {
            Rulebook(chapters, onBack = onClose, opened = opened) {
                Hint(stringResource(Res.string.rb_game_rules, session.rules.base.name))
                if (session.rules.changedBlocks.isNotEmpty()) {
                    val changes =
                        joinedList(
                            session.rules.changedBlocks.keys
                                .map { stringResource(it.label()) },
                        )
                    Hint(stringResource(Res.string.rules_changed, changes), color = AppColors.warning)
                }
            }
        }
    }
}

package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_rolling
import com.jesuslcorominas.mesademando.ui.resources.combat_tap_to_close
import com.jesuslcorominas.mesademando.ui.resources.combat_tie_reroll
import com.jesuslcorominas.mesademando.ui.resources.combat_title
import com.jesuslcorominas.mesademando.ui.resources.hud_close
import com.jesuslcorominas.mesademando.ui.settings.AnimationLevel
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import org.jetbrains.compose.resources.stringResource

/**
 * The dice of the player's combat in large, over the board: a card on the veil of dialogs with the state of
 * the roll, the dice of each side under its label, as large as fit, and at the end the same result as the panel.
 * [stage] is the [CombatPanelModel.Stage.Rolling] or [CombatPanelModel.Stage.Played] of the panel while the popup is
 * open, null when closed. A tap anywhere, or «Close», calls [onSkip] while the dice roll (they stop on the result)
 * and [onClose] once they lie still. It fades in and out as the dialogs do for [animation]; with no animation, or
 * when the system asks for less motion, it shows the dice already still and the result, at once. In a [wide] window
 * the sides go side by side and «Tap to close» beside the title; otherwise one under the other and at the foot.
 * It takes the keyboard focus while open: Enter or Space do what a tap does, and Tab does not leave it.
 */
@Composable
internal fun DicePopup(
    context: GameContext,
    stage: CombatPanelModel.Stage?,
    animation: AnimationLevel,
    wide: Boolean,
    onSkip: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val level = diceLevel(animation)
    // What it showed last, to fade out with it once closed.
    val shown = remember { Shown() }
    if (stage is CombatPanelModel.Stage.Rolling || stage is CombatPanelModel.Stage.Played) shown.stage = stage
    val open = stage is CombatPanelModel.Stage.Rolling || stage is CombatPanelModel.Stage.Played
    AnimatedVisibility(
        visible = open,
        modifier = modifier,
        enter = enter(level),
        exit = exit(level),
    ) {
        val current = shown.stage ?: return@AnimatedVisibility
        when (current) {
            // With no animation the roll stops at once; meanwhile, the dice already still and the result.
            is CombatPanelModel.Stage.Rolling ->
                RollingDice(level, onSkip, current.outcome.rounds.size) { progress ->
                    val rolling = progress.takeUnless { level == AnimationLevel.NONE }
                    Layer(context, current.faces, current.outcome, rolling, wide, onSkip, onClose)
                }
            is CombatPanelModel.Stage.Played ->
                Layer(context, context.ruleset.config.combat.system.faces, current.outcome, null, wide, onSkip, onClose)
            else -> Unit
        }
    }
}

/** The stage shown last; not state: it only keeps what to fade out with. */
private class Shown {
    var stage: CombatPanelModel.Stage? = null
}

/** The veil and the card; [progress] of the roll, null once the dice lie still. */
@Composable
private fun Layer(
    context: GameContext,
    faces: List<Int>,
    outcome: CombatPanelModel.Outcome,
    progress: Float?,
    wide: Boolean,
    onSkip: () -> Unit,
    onClose: () -> Unit,
) {
    val done = progress == null
    val skip by rememberUpdatedState(onSkip)
    val close by rememberUpdatedState(onClose)
    val finished by rememberUpdatedState(done)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val moment = if (progress == null) null else DiceRoll.Timeline(outcome.rounds.size).at(progress)
    val roundIndex = moment?.round ?: outcome.rounds.lastIndex
    val round = outcome.rounds.getOrNull(roundIndex)
    val title =
        when {
            moment == null -> Res.string.combat_title
            moment.pausing -> Res.string.combat_tie_reroll
            else -> Res.string.combat_rolling
        }
    val content = AppColors["on-surface"]
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(VEIL)
            // A tap anywhere; with no semantics of its own, so the card keeps its texts for the screen reader.
            .pointerInput(Unit) { detectTapGestures { if (finished) close() else skip() } }
            .focusRequester(focus)
            .focusable()
            .testTag(DICE_POPUP_TEST_TAG)
            .onKeyEvent { event ->
                val press = event.type == KeyEventType.KeyUp && event.key in PRESS_KEYS
                if (press) {
                    if (finished) {
                        close()
                    } else {
                        skip()
                    }
                }
                press
            }
            // In landscape the height is short: less room around the card and between its blocks.
            .padding(horizontal = CARD_MARGIN.dp, vertical = if (wide) CARD_MARGIN_WIDE.dp else CARD_MARGIN.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = CARD_MAX_WIDTH.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(RoundedCornerShape(CARD_RADIUS.dp))
                .background(AppColors["surface-container"])
                .padding(if (wide) 16.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (wide) CARD_GAP_WIDE.dp else CARD_GAP.dp),
        ) {
            val heading: @Composable (Modifier) -> Unit = { headingModifier ->
                Text(
                    stringResource(title),
                    color = content,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = headingModifier.semantics { heading() },
                )
            }
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    heading(Modifier.weight(1f))
                    Foot(done, onClose)
                }
            } else {
                heading(Modifier)
            }
            if (round != null) {
                Dice(
                    faces,
                    outcome,
                    round,
                    roundIndex,
                    moment?.progress ?: 1f,
                    stacked = !wide,
                    Modifier.weight(1f, fill = false),
                )
            }
            // Kept from the start, unseen and unheard, so the dice keep their size when it shows.
            val hidden = if (done) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}
            Box(hidden) { Verdict(context, outcome, content) }
            if (!wide) Foot(done, onClose, Modifier.fillMaxWidth())
        }
    }
}

/** The dice, as large as fit in the room they get; scrolled only if not even the smallest fit. */
@Composable
private fun Dice(
    faces: List<Int>,
    outcome: CombatPanelModel.Outcome,
    round: CombatRound,
    roundIndex: Int,
    progress: Float,
    stacked: Boolean,
    modifier: Modifier,
) {
    // The same size all the roll long: from the most dice any round throws.
    val attackers = outcome.rounds.maxOf { it.attackerFaces.size }
    val defenders = outcome.rounds.maxOf { it.defenderFaces.size }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val label =
        with(density) {
            measurer
                .measure("A", TextStyle(fontSize = GroupLook.LARGE.label.sp))
                .size.height
                .toDp()
                .value
        }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth.value
        val height = maxHeight.value
        val size = DicePopupLayout.dieSize(width, height, attackers, defenders, stacked, label)
        val fits = DicePopupLayout.fits(size, width, height, attackers, defenders, stacked, label)
        Box(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())) {
            DiceGroups(faces, round, roundIndex, progress, dieSize = size, stacked = stacked)
        }
    }
}

/** «Tap to close» and «Close», once the dice lie still; their room kept, unseen, while they roll. */
@Composable
private fun Foot(
    done: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hidden = if (done) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}
    Row(
        modifier.then(hidden),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.combat_tap_to_close),
            color = AppColors["on-surface-variant"],
            fontSize = 13.sp,
            modifier = Modifier.weight(1f, fill = false),
        )
        TextButton(onClose, Modifier.heightIn(min = 44.dp), enabled = done) {
            Text(stringResource(Res.string.hud_close))
        }
    }
}

/** DESIGN, «Movimiento»: dialogs come in in 250 ms decelerating and go in 200 ms accelerating; half with «Fast». */
private fun enter(level: AnimationLevel): EnterTransition =
    when (level) {
        AnimationLevel.NONE -> EnterTransition.None
        else -> fadeIn(tween(scaled(ENTER_MILLIS, level), easing = DECELERATE))
    }

private fun exit(level: AnimationLevel): ExitTransition =
    when (level) {
        AnimationLevel.NONE -> ExitTransition.None
        else -> fadeOut(tween(scaled(EXIT_MILLIS, level), easing = ACCELERATE))
    }

private fun scaled(
    millis: Int,
    level: AnimationLevel,
): Int = if (level == AnimationLevel.FAST) millis / 2 else millis

/** The keys that do what a tap does. */
private val PRESS_KEYS = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar)

private const val ENTER_MILLIS = 250
private const val EXIT_MILLIS = 200
private val DECELERATE = CubicBezierEasing(0f, 0f, 0f, 1f)
private val ACCELERATE = CubicBezierEasing(0.3f, 0f, 1f, 1f)

/** DESIGN, «Diálogo»: the veil at 72 %. */
private val VEIL = AppColors["veil"].copy(alpha = 0.72f)

/** Test tag of the layer of the popup: what the keyboard focus must not leave. */
internal const val DICE_POPUP_TEST_TAG = "dice-popup"

private const val CARD_MARGIN = 12
private const val CARD_MARGIN_WIDE = 8
private const val CARD_MAX_WIDTH = 560
private const val CARD_RADIUS = 16
private const val CARD_GAP = 12
private const val CARD_GAP_WIDE = 8

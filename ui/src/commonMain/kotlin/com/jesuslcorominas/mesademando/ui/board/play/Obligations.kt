package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.ui.board.BoardStyle
import com.jesuslcorominas.mesademando.ui.components.joinedList
import com.jesuslcorominas.mesademando.ui.game.hud.counterTypeName
import com.jesuslcorominas.mesademando.ui.game.hud.nationName
import com.jesuslcorominas.mesademando.ui.game.hud.placeName
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_hint_idle
import com.jesuslcorominas.mesademando.ui.resources.combat_obligation_go
import com.jesuslcorominas.mesademando.ui.resources.combat_obligation_line
import com.jesuslcorominas.mesademando.ui.resources.combat_obligations
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import org.jetbrains.compose.resources.stringResource

/**
 * A zone of control obligation still open, as the engine gives it ([Combat.openObligations]): [counter], on
 * [hex], has to attack one of [targets] before the combat phase can close.
 */
data class Obligation(
    val counter: CounterId,
    val hex: HexCoord,
    val targets: List<HexCoord>,
) {
    companion object {
        /** The open obligations of [state], in the engine's order (the first is the one that refuses the phase). */
        fun of(
            context: GameContext,
            state: GameState,
        ): List<Obligation> =
            Combat.openObligations(context, state).mapNotNull { (counter, targets) ->
                state.hexOf(counter)?.let { Obligation(counter, it, targets) }
            }
    }
}

/**
 * What [obligation] asks, in the player's words: the nation and the type of the counter, where it stands and
 * the places it may attack. Places named alike (two hexes of one territory) are said once: the map marks each.
 */
@Composable
internal fun obligationText(
    context: GameContext,
    obligation: Obligation,
): String {
    val data = context.counter(obligation.counter)
    val nation = data?.let { nationName(context, it.nation) } ?: obligation.counter.value
    val type = data?.let { counterTypeName(it.type).lowercase() }.orEmpty()
    val targets = joinedList(obligation.targets.map { placeName(context, it) }.distinct())
    return stringResource(Res.string.combat_obligation_line, nation, type, placeName(context, obligation.hex), targets)
}

/**
 * The combat phase with no combat selected: the pending obligations by zone of control, one line each, and how
 * to start a combat. A tap on a line goes to its obligation ([onObligation]: the map centres the counter and
 * proposes its combat). Over the idle content of the HUD panel, or in the combat panel. The list keeps a
 * bounded height and scrolls, so that with large text on a small phone it leaves room for the rest.
 */
@Composable
fun CombatPrompt(
    context: GameContext,
    style: BoardStyle,
    model: CombatPanelModel,
    onObligation: (Obligation) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (model.obligations.isNotEmpty()) {
            Text(
                stringResource(Res.string.combat_obligations, model.obligations.size),
                color = AppColors["warning"],
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Column(Modifier.heightIn(max = OBLIGATIONS_MAX_HEIGHT.dp).verticalScroll(rememberScrollState())) {
                val go = stringResource(Res.string.combat_obligation_go)
                for (obligation in model.obligations) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clickable(onClickLabel = go, role = Role.Button) { onObligation(obligation) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // «→» for the eye, as the badge on the obliged counter; the sentence says it all to a reader.
                        Text(
                            "→",
                            color = AppColors["warning"],
                            fontSize = 15.sp,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                        Text(
                            obligationText(context, obligation),
                            color = style.floatingContent,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        CombatHint(Res.string.combat_hint_idle, style.floatingContent)
    }
}

/** Height the list of obligations may take before it scrolls. */
private const val OBLIGATIONS_MAX_HEIGHT = 180

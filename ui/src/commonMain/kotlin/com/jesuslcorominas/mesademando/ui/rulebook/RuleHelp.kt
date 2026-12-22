package com.jesuslcorominas.mesademando.ui.rulebook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.combat.CombatModifier
import com.jesuslcorominas.mesademando.core.movement.MovementRejection
import com.jesuslcorominas.mesademando.core.ruleset.MountainDefense
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.rb_help_already_moved
import com.jesuslcorominas.mesademando.ui.resources.rb_help_forbidden
import com.jesuslcorominas.mesademando.ui.resources.rb_help_modifier_combined
import com.jesuslcorominas.mesademando.ui.resources.rb_help_modifier_mountain_add
import com.jesuslcorominas.mesademando.ui.resources.rb_help_modifier_mountain_multiply
import com.jesuslcorominas.mesademando.ui.resources.rb_help_modifier_river
import com.jesuslcorominas.mesademando.ui.resources.rb_help_move_illegal
import com.jesuslcorominas.mesademando.ui.resources.rb_help_not_on_map
import com.jesuslcorominas.mesademando.ui.resources.rb_help_occupied
import com.jesuslcorominas.mesademando.ui.resources.rb_help_see_rule
import com.jesuslcorominas.mesademando.ui.resources.rb_help_too_far
import com.jesuslcorominas.mesademando.ui.resources.rb_help_unreachable
import com.jesuslcorominas.mesademando.ui.resources.rb_help_wrong_terrain
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A reason of the engine put in words, with its [args], and the [chapter] of the rulebook that explains it. */
data class RuleHelp(
    val text: StringResource,
    val chapter: ChapterId,
    val args: List<Int> = emptyList(),
)

/** Why a counter cannot end its move in a hex, from the engine's [reason]. */
fun movementHelp(reason: MovementRejection): RuleHelp =
    when (reason) {
        is MovementRejection.AlreadyMoved -> RuleHelp(Res.string.rb_help_already_moved, ChapterId.MOVEMENT)
        is MovementRejection.NotOnMap -> RuleHelp(Res.string.rb_help_not_on_map, ChapterId.TRANSPORT)
        is MovementRejection.WrongTerrain -> RuleHelp(Res.string.rb_help_wrong_terrain, ChapterId.MOVEMENT)
        is MovementRejection.ForbiddenTerritory -> RuleHelp(Res.string.rb_help_forbidden, ChapterId.MOVEMENT)
        is MovementRejection.DestinationOccupied -> RuleHelp(Res.string.rb_help_occupied, ChapterId.MAP)
        is MovementRejection.TooFar ->
            RuleHelp(Res.string.rb_help_too_far, ChapterId.MOVEMENT, listOf(reason.cost, reason.allowance))
        is MovementRejection.Unreachable -> RuleHelp(Res.string.rb_help_unreachable, ChapterId.MOVEMENT)
        // Reasons of a given path; the board never asks for a path of its own.
        is MovementRejection.NotMovementPhase,
        is MovementRejection.NotAdjacent,
        is MovementRejection.RepeatedHex,
        is MovementRejection.Blocked,
        is MovementRejection.StoppedByZoneOfControl,
        -> RuleHelp(Res.string.rb_help_move_illegal, ChapterId.MOVEMENT)
    }

/** What [modifier] does to a counter in a combat, in a few words: «Mountain: factor ×2». */
@Composable
fun modifierText(modifier: CombatModifier): String =
    when (modifier) {
        is CombatModifier.Mountain ->
            when (val defense = modifier.defense) {
                is MountainDefense.MultiplyFactor ->
                    stringResource(
                        Res.string.rb_help_modifier_mountain_multiply,
                        defense.factor,
                    )
                is MountainDefense.AddToRoll -> stringResource(Res.string.rb_help_modifier_mountain_add, defense.bonus)
            }
        is CombatModifier.River -> stringResource(Res.string.rb_help_modifier_river, modifier.bonus)
        is CombatModifier.Combined -> stringResource(Res.string.rb_help_modifier_combined, modifier.factor)
    }

/**
 * [help] as a line of a panel, with «See rule» to open its chapter over the board when the game offers the
 * rulebook ([LocalOpenRule]).
 */
@Composable
fun RuleHelpLine(
    help: RuleHelp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val open = LocalOpenRule.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(help.text, *help.args.toTypedArray()), color = color, fontSize = 14.sp)
        if (open != null) {
            TextButton(onClick = { open(help.chapter) }, Modifier.heightIn(min = 44.dp)) {
                Text(stringResource(Res.string.rb_help_see_rule))
            }
        }
    }
}

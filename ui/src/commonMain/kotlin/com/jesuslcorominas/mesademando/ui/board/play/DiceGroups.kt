package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.core.combat.CombatRound
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.combat_attackers
import com.jesuslcorominas.mesademando.ui.resources.combat_defenders
import com.jesuslcorominas.mesademando.ui.resources.combat_dice_description
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The dice of [round] of a combat with the [faces] of the system, attackers and defenders side by side, each
 * under its label: old dark bone the attackers, lighter bone the defenders. At [progress] 1 they lie at rest on
 * the faces the engine threw; before, they roll towards them. [roundIndex] gives each round its own turns. Under
 * the dice of each side, its [attackerDetail] and [defenderDetail], if any. For the screen reader, one sentence with
 * the faces of both sides, and then the details.
 *
 * In the panel the dice go at 44 dp (36 dp when a side has more than three) with the sides side by side. The popup
 * of the roll gives them its own [dieSize], with more room between them and larger labels, and [stacked] lays the
 * sides one under the other, each across the whole width.
 */
@Composable
internal fun DiceGroups(
    faces: List<Int>,
    round: CombatRound,
    roundIndex: Int,
    progress: Float,
    modifier: Modifier = Modifier,
    attackerDetail: @Composable () -> Unit = {},
    defenderDetail: @Composable () -> Unit = {},
    dieSize: Int? = null,
    stacked: Boolean = false,
) {
    val attackers = round.attackerFaces
    val defenders = round.defenderFaces
    // Smaller dice when a side has more than fit in a row of its half of a phone at full size.
    val size = dieSize ?: if (maxOf(attackers.size, defenders.size) > DICE_PER_ROW) DIE_MIN_DP else DIE_DP
    val look = if (dieSize != null) GroupLook.LARGE else GroupLook.PANEL
    val description =
        stringResource(Res.string.combat_dice_description, attackers.joinToString(", "), defenders.joinToString(", "))
    val sides: @Composable (Modifier) -> Unit = { sideModifier ->
        // The sentence goes on the first group; the labels and the dice of both say nothing on their own.
        Group(
            Res.string.combat_attackers,
            faces,
            attackers,
            0,
            DieMaterial.DARK_BONE,
            size,
            roundIndex,
            progress,
            look,
            sideModifier,
            Modifier.clearAndSetSemantics { contentDescription = description },
            attackerDetail,
        )
        Group(
            Res.string.combat_defenders,
            faces,
            defenders,
            attackers.size,
            DieMaterial.LIGHT_BONE,
            size,
            roundIndex,
            progress,
            look,
            sideModifier,
            Modifier.clearAndSetSemantics {},
            defenderDetail,
        )
    }
    if (stacked) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SIDE_GAP.dp)) {
            sides(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SIDE_GAP.dp)) {
            sides(Modifier.weight(1f))
        }
    }
}

/** The room and the labels of the dice: tight in the panel, wider in the popup of the roll. */
internal enum class GroupLook(
    val gap: Int,
    val label: Int,
) {
    PANEL(gap = 4, label = 12),
    LARGE(gap = 8, label = 13),
}

@Composable
private fun Group(
    label: StringResource,
    faces: List<Int>,
    values: List<Int>,
    firstSeat: Int,
    material: DieMaterial,
    size: Int,
    roundIndex: Int,
    progress: Float,
    look: GroupLook,
    modifier: Modifier,
    said: Modifier,
    detail: @Composable () -> Unit,
) {
    val mesh = DieMesh.of(faces.size)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(said, verticalArrangement = Arrangement.spacedBy(LABEL_GAP.dp)) {
            Text(stringResource(label).uppercase(), color = AppColors["on-surface-variant"], fontSize = look.label.sp)
            Dice(faces, values, firstSeat, material, size, look.gap, roundIndex, progress, mesh)
        }
        detail()
    }
}

@Composable
private fun Dice(
    faces: List<Int>,
    values: List<Int>,
    firstSeat: Int,
    material: DieMaterial,
    size: Int,
    gap: Int,
    roundIndex: Int,
    progress: Float,
    mesh: DieMesh,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(gap.dp),
        verticalArrangement = Arrangement.spacedBy(gap.dp),
    ) {
        values.forEachIndexed { i, value ->
            val seat = firstSeat + i
            val pose = DiceRoll.pose(mesh, restingFace(faces, value, seat), seat, roundIndex, progress)
            Die3D(
                faces,
                pose.rotation,
                material,
                seat,
                DiceRoll.faceAt(faces, progress, seat, value),
                size = size.dp,
                shift = pose.shift,
            )
        }
    }
}

/** Dice of full size in a row of half the panel of a phone of 360 dp. */
private const val DICE_PER_ROW = 3

/** Between the sides, across or one under the other. */
internal const val SIDE_GAP = 16

/** Between the label of a side and its dice. */
internal const val LABEL_GAP = 4

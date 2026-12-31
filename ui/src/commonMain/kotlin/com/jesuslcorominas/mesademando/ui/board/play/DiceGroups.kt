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
) {
    val attackers = round.attackerFaces
    val defenders = round.defenderFaces
    // Smaller dice when a side has more than fit in a row of its half of a phone at full size.
    val size = if (maxOf(attackers.size, defenders.size) > DICE_PER_ROW) DIE_MIN_DP else DIE_DP
    val description =
        stringResource(Res.string.combat_dice_description, attackers.joinToString(", "), defenders.joinToString(", "))
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
            Modifier.weight(1f),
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
            Modifier.weight(1f),
            Modifier.clearAndSetSemantics {},
            defenderDetail,
        )
    }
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
    modifier: Modifier,
    said: Modifier,
    detail: @Composable () -> Unit,
) {
    val mesh = DieMesh.of(faces.size)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(said, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(label).uppercase(), color = AppColors["on-surface-variant"], fontSize = 12.sp)
            Dice(faces, values, firstSeat, material, size, roundIndex, progress, mesh)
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
    roundIndex: Int,
    progress: Float,
    mesh: DieMesh,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DICE_GAP.dp),
        verticalArrangement = Arrangement.spacedBy(DICE_GAP.dp),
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

private const val DICE_GAP = 4

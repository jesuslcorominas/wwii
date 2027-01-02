package com.jesuslcorominas.mesademando.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.side_axis
import com.jesuslcorominas.mesademando.ui.resources.side_axis_of
import com.jesuslcorominas.mesademando.ui.resources.side_neutral
import com.jesuslcorominas.mesademando.ui.resources.side_neutral_of
import com.jesuslcorominas.mesademando.ui.resources.side_ussr
import com.jesuslcorominas.mesademando.ui.resources.side_ussr_of
import com.jesuslcorominas.mesademando.ui.resources.side_western_allies
import com.jesuslcorominas.mesademando.ui.resources.side_western_allies_of
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * How a side looks in the interface: its translated name, its colors (tokens `side-*`) and the shape of its
 * counters. The only place of the interface that knows the sides of the `Side` enum; which sides play
 * always comes from the data.
 */
internal object SidePresentation {
    private class Look(
        val name: StringResource,
        /** The name with what «of» needs before it in each language: «del Eje». */
        val nameOf: StringResource,
        /** Suffix of the `side-<token>` color tokens. */
        val token: String,
        /** Corner of the counter body on its 64-unit grid (`rounded.counter-*`); null for the chamfer. */
        val cornerOf64: Int?,
    )

    private fun look(side: Side): Look =
        when (side) {
            Side.AXIS -> Look(Res.string.side_axis, Res.string.side_axis_of, "axis", cornerOf64 = 3)
            Side.WESTERN_ALLIES ->
                Look(
                    Res.string.side_western_allies,
                    Res.string.side_western_allies_of,
                    "western",
                    cornerOf64 = 16,
                )
            Side.USSR -> Look(Res.string.side_ussr, Res.string.side_ussr_of, "soviet", cornerOf64 = null)
            Side.NEUTRAL -> Look(Res.string.side_neutral, Res.string.side_neutral_of, "neutral", cornerOf64 = 3)
        }

    /** Chamfer of the soviet counter on its 64-unit grid (`rounded.counter-soviet-chamfer`). */
    private const val CHAMFER_OF_64 = 12

    fun name(side: Side): StringResource = look(side).name

    fun nameOf(side: Side): StringResource = look(side).nameOf

    fun fill(side: Side): Color = AppColors["side-${look(side).token}"]

    fun border(side: Side): Color = AppColors["side-${look(side).token}-border"]

    fun shape(
        side: Side,
        size: Dp,
    ): Shape {
        val corner = look(side).cornerOf64
        return if (corner == null) {
            CutCornerShape(size * CHAMFER_OF_64 / 64)
        } else {
            RoundedCornerShape(size * corner / 64)
        }
    }
}

/** Name of [side] in the language of the interface. */
@Composable
internal fun sideName(side: Side): String = stringResource(SidePresentation.name(side))

/** Small counter-shaped swatch of [side], so sides are told apart by shape as well as color. */
@Composable
internal fun SideSwatch(
    side: Side,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    val shape = SidePresentation.shape(side, size)
    Box(
        modifier
            .size(size)
            .background(SidePresentation.fill(side), shape)
            .border(1.5.dp, SidePresentation.border(side), shape),
    )
}

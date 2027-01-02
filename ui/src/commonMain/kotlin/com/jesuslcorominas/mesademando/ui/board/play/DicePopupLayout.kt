package com.jesuslcorominas.mesademando.ui.board.play

import kotlin.math.floor

/**
 * The size of the dice in the popup of the roll: the largest side, from [MIN_DP] to [MAX_DP], with which the dice of
 * both sides fit in the room left for them, laid out as [DiceGroups] lays them out with [GroupLook.LARGE]: each side
 * under its label, in rows that wrap, the sides one under the other ([stacked]) or side by side.
 */
internal object DicePopupLayout {
    /** The smallest die of the panel: below it the popup would show nothing the panel does not. */
    const val MIN_DP = DIE_MIN_DP

    const val MAX_DP = 96

    /**
     * The largest side of a die with which [attackers] and [defenders] dice fit in [width] by [height] dp, with
     * labels [label] dp high; [MIN_DP] when not even those fit (the room then scrolls).
     */
    fun dieSize(
        width: Float,
        height: Float,
        attackers: Int,
        defenders: Int,
        stacked: Boolean,
        label: Float,
    ): Int =
        (MAX_DP downTo MIN_DP).firstOrNull { fits(it, width, height, attackers, defenders, stacked, label) } ?: MIN_DP

    /** Whether dice of [size] dp fit, as [dieSize] measures them. */
    fun fits(
        size: Int,
        width: Float,
        height: Float,
        attackers: Int,
        defenders: Int,
        stacked: Boolean,
        label: Float,
    ): Boolean {
        val column = if (stacked) width else (width - SIDE_GAP) / 2
        // A little less than the room, for the rounding of the layout to whole pixels.
        val usable = column - ROUNDING
        if (size > usable) return false
        val perRow = floor((usable + GroupLook.LARGE.gap) / (size + GroupLook.LARGE.gap)).toInt().coerceAtLeast(1)
        val heights = listOf(attackers, defenders).map { side(it, perRow, size, label) }
        val needed = if (stacked) heights.sum() + SIDE_GAP else heights.max()
        return needed <= height - ROUNDING
    }

    /** The height of a side of [dice] dice, [perRow] to a row. */
    private fun side(
        dice: Int,
        perRow: Int,
        size: Int,
        label: Float,
    ): Float {
        val rows = (dice.coerceAtLeast(1) + perRow - 1) / perRow
        return label + LABEL_GAP + rows * size + (rows - 1) * GroupLook.LARGE.gap
    }

    private const val ROUNDING = 1f
}

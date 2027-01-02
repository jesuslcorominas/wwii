package com.jesuslcorominas.mesademando.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Corner radii of `tokens.json` (`rounded`) the interface uses, by token name, in dp. */
internal object AppRadii {
    val tokens: Map<String, Dp> =
        mapOf(
            "xs" to 2.dp,
            "sm" to 6.dp,
            "md" to 10.dp,
            "lg" to 12.dp,
            "xl" to 16.dp,
            "full" to 9999.dp,
        )

    val xs get() = tokens.getValue("xs")
    val sm get() = tokens.getValue("sm")
    val md get() = tokens.getValue("md")
    val lg get() = tokens.getValue("lg")
    val xl get() = tokens.getValue("xl")
    val full get() = tokens.getValue("full")

    val shapes: Shapes =
        Shapes(
            extraSmall = RoundedCornerShape(xs),
            small = RoundedCornerShape(sm),
            medium = RoundedCornerShape(md),
            large = RoundedCornerShape(lg),
            extraLarge = RoundedCornerShape(xl),
        )
}

/** Spacing of `tokens.json` (`spacing`) the interface uses, by token name, in dp. */
internal object AppSpacing {
    val tokens: Map<String, Dp> =
        mapOf(
            "xxs" to 4.dp,
            "xs" to 6.dp,
            "sm" to 8.dp,
            "md" to 12.dp,
            "lg" to 16.dp,
            "xl" to 20.dp,
            "xxl" to 24.dp,
            "xxxl" to 32.dp,
            "touch-target" to 44.dp,
        )

    val xxs get() = tokens.getValue("xxs")
    val xs get() = tokens.getValue("xs")
    val sm get() = tokens.getValue("sm")
    val md get() = tokens.getValue("md")
    val lg get() = tokens.getValue("lg")
    val xl get() = tokens.getValue("xl")
    val xxl get() = tokens.getValue("xxl")
    val xxxl get() = tokens.getValue("xxxl")
    val touchTarget get() = tokens.getValue("touch-target")
}

/** Heights of the components of `tokens.json` the menus use, by `component.property`, in dp. */
internal object AppComponentSizes {
    val tokens: Map<String, Dp> =
        mapOf(
            "button-primary.height" to 44.dp,
            "button-primary-large.height" to 56.dp,
            "button-secondary.height" to 44.dp,
            "list-row.height" to 56.dp,
            "switch.width" to 52.dp,
            "switch.height" to 32.dp,
            "slider.trackHeight" to 4.dp,
            "slider.thumbSize" to 20.dp,
        )

    operator fun get(token: String): Dp = tokens.getValue(token)
}

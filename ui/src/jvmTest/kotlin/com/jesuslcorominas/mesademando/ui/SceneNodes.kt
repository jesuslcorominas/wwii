package com.jesuslcorominas.mesademando.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.toSize

/** Reading and pressing what an off screen [ImageComposeScene] shows, by its semantics. */

private fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }

/** Every node on screen, dialogs included. With [merged], a button and its text are one node. */
fun ImageComposeScene.nodes(merged: Boolean = true): List<SemanticsNode> =
    semanticsOwners.flatMap { (if (merged) it.rootSemanticsNode else it.unmergedRootSemanticsNode).tree() }

/** The texts and content descriptions of the node. */
val SemanticsNode.labels: List<String>
    get() =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

/** Everything written on screen. */
fun ImageComposeScene.labels(): List<String> = nodes().flatMap { it.labels }

fun ImageComposeScene.node(label: String): SemanticsNode? = nodes().firstOrNull { label in it.labels }

fun ImageComposeScene.tagged(tag: String): SemanticsNode? =
    nodes(merged = false).firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

/** Where the node is laid out, whether or not something clips it. */
val SemanticsNode.layoutBounds: Rect get() = Rect(positionInRoot, size.toSize())

fun SemanticsNode.click() {
    val action = config.getOrNull(SemanticsActions.OnClick)?.action
    check(action != null) { "$labels cannot be pressed" }
    action()
}

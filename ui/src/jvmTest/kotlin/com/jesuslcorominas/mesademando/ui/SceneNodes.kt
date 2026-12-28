package com.jesuslcorominas.mesademando.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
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

/** How the text of the node is laid out, or null when it is not a text. */
fun SemanticsNode.layout(): TextLayoutResult? {
    val results = mutableListOf<TextLayoutResult>()
    config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
    return results.firstOrNull()
}

/** The texts on screen with a line that ends inside a word, with a bar where it does. */
fun ImageComposeScene.brokenWords(): List<String> =
    nodes(merged = false).mapNotNull { it.layout() }.mapNotNull { layout ->
        val text = layout.layoutInput.text.text
        val breaks =
            (0 until layout.lineCount - 1)
                .map { layout.getLineEnd(it) }
                .filter {
                    it in 1 until text.length && text[it - 1].isLetterOrDigit() && text[it].isLetterOrDigit()
                }
        breaks.takeIf { it.isNotEmpty() }?.foldRight(text) { at, shown -> shown.replaceRange(at, at, "|") }
    }

/** The texts on screen with a line wider than the room it has, or that do not show all their letters. */
fun ImageComposeScene.cutTexts(): List<String> =
    nodes(merged = false).mapNotNull { node ->
        val layout = node.layout() ?: return@mapNotNull null
        val text = layout.layoutInput.text.text
        val lines = 0 until layout.lineCount
        val widest = lines.maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
        val shown = layout.getLineEnd(layout.lineCount - 1, visibleEnd = true)
        text.takeIf {
            widest > node.size.width + ROUNDING_PX ||
                lines.any(layout::isLineEllipsized) ||
                shown < text.trimEnd().length
        }
    }

/** The size of a node is in whole pixels, and that of its text is not. */
private const val ROUNDING_PX = 1f

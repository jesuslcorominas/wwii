package com.jesuslcorominas.mesademando.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.use
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import java.awt.EventQueue
import java.util.concurrent.Executor

/**
 * The thread the desktop app draws on. Compose changes the scene from it whatever the context of the scene, and by
 * default the scene goes on with its timers and its background work in other threads: drawn from any other thread,
 * it breaks now and then.
 */
private val UI_THREAD = Executor { EventQueue.invokeLater(it) }.asCoroutineDispatcher()

/**
 * Composes [content] off screen and plays [body] on it, all on the thread the desktop app draws on. The only place
 * where the tests create a scene. To wait between frames, [body] suspends: it must never block the thread, as the
 * timers and the background work of the scene need it.
 */
fun <T> onScene(
    width: Int,
    height: Int,
    density: Density = Density(1f),
    content: @Composable () -> Unit,
    body: suspend (ImageComposeScene) -> T,
): T {
    check(!EventQueue.isDispatchThread()) { "A scene cannot be created from inside another one: it would never end" }
    return runBlocking(UI_THREAD) {
        ImageComposeScene(width, height, density, coroutineContext = UI_THREAD, content = content).use { body(it) }
    }
}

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

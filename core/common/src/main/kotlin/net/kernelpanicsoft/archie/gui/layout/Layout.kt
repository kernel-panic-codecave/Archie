package net.kernelpanicsoft.archie.gui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.nodes.LayoutNodeApplier

/**
 * Adds a node to the screen. Every widget is made with this. Use it for one that measures or draws itself.
 * ```kotlin
 * @Composable
 * fun RedBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
 *     Layout(
 *         name = "RedBox",
 *         measurePolicy = { _, measurables, constraints ->
 *             val placeables = measurables.map { it.measure(constraints) }
 *             MeasureResult(constraints.maxWidth, constraints.maxHeight) {
 *                 placeables.forEach { it.placeAt(0, 0) }
 *             }
 *         },
 *         renderer = object : Renderer {
 *             override fun render(
 *                 node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
 *             ) {
 *                 guiGraphics.fill(x, y, x + node.width, y + node.height, 0xFFFF0000.toInt())
 *             }
 *         },
 *         modifier = modifier,
 *         content = content,
 *     )
 * }
 * ```
 *
 * @param name the node's name, shown in the debug overlay and used by tests to find it
 * @param measurePolicy sizes the node and places its children
 * @param renderer draws the node
 */
@Composable
inline fun Layout(
	name: String,
	measurePolicy: MeasurePolicy,
	renderer: Renderer = EmptyRenderer,
	modifier: Modifier = Modifier,
	content: @Composable () -> Unit = {}
) {
	ComposeNode<LayoutNode, LayoutNodeApplier>(
		factory = { LayoutNode(name) },
		update = {
			set(measurePolicy) { this.measurePolicy = it }
			set(renderer) { this.renderer = it }
			set(modifier) { this.modifier = it }
		},
		content = content,
	)
}
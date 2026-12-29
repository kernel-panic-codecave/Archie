package net.kernelpanicsoft.archie.gui.layout

import androidx.compose.runtime.Stable
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.modifiers.Constraints
import net.minecraft.client.gui.GuiGraphics

/** The node being measured, a [LayoutNode]. Cast it to read the node's modifiers. */
interface MeasureScope

/**
 * A node's size, and how its children are placed.
 *
 * @property width the width in pixels
 * @property height the height in pixels
 * @property placer places the children
 */
data class MeasureResult(
    val width: Int,
    val height: Int,
    val placer: Placer,
)

/** Sizes a node and places its children. */
@Stable
fun interface MeasurePolicy {
    /**
     * Measures the children and decides the node's size.
     *
     * @param scope the node being measured, a [LayoutNode]
     * @param measurables the children
     * @param constraints the size allowed by the parent
     */
    fun measure(scope: MeasureScope, measurables: List<Measurable>, constraints: Constraints): MeasureResult
}

/** Places a node's children, by calling [Placeable.placeAt] on each. Called once everything has been measured. */
@Stable
fun interface Placer {
    /** Executes all [Placeable.placeAt] calls for this layout pass. */
    fun placeChildren()
}

/** Draws a node. */
@Stable
interface Renderer {
    /** Draws below the children, such as a background. */
    fun render(
	    node: UINode, x: Int, y: Int,
	    guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
    ) {}

    /** Draws on top of the children. */
    fun renderAfterChildren(
	    node: UINode, x: Int, y: Int,
	    guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
    ) {}
}

/**
 * A node that can participate in a layout pass by returning a [Placeable].
 */
interface Measurable {
    /**
     * Measures this node. The result is used to place it.
     *
     * @param constraints the size allowed by the parent
     */
    fun measure(constraints: Constraints): Placeable
}

/**
 * The result of measuring a node, which can subsequently be positioned via [placeAt].
 */
interface Placeable {
    /** The measured width in pixels. */
    var width: Int

    /** The measured height in pixels. */
    var height: Int

    /** Places this node, relative to its parent. */
    fun placeAt(x: Int, y: Int)

    /** Places this node using an [IntOffset] convenience type. */
    fun placeAt(offset: IntOffset) = placeAt(offset.x, offset.y)

    /** The measured size as an [IntSize] value. */
    val size: IntSize get() = IntSize(width, height)
}

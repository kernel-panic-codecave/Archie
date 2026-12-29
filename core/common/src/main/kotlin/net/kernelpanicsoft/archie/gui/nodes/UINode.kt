package net.kernelpanicsoft.archie.gui.nodes

import net.kernelpanicsoft.archie.gui.layout.LayoutNode
import net.kernelpanicsoft.archie.gui.layout.MeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.minecraft.client.gui.GuiGraphics

/** A node on the screen: its size, position, modifiers and children. */
interface UINode {
	/** Determines how this node measures and places its children. */
	var measurePolicy: MeasurePolicy

	/** Draws this node, but not its children. */
	var renderer: Renderer

	/** The chained [Modifier] applied to this node. */
	var modifier: Modifier

	/** This node's measured width, in pixels. */
	var width: Int

	/** This node's measured height, in pixels. */
	var height: Int

	/** This node's placed x position, in pixels, relative to its parent. */
	var x: Int

	/** This node's placed y position, in pixels, relative to its parent. */
	var y: Int

	/**
	 * The [TextureStates][net.kernelpanicsoft.archie.gui.composables.theme.TextureStates] state last drawn, such as
	 * `"focused"`, or `null` if the node has none. Set by the [Renderer] so that tests can check it.
	 */
	var renderState: String?

	/**
	 * Draws this node and its children.
	 *
	 * @param x the position on the screen
	 * @param y the position on the screen
	 * @param mouseX the mouse's position on the screen
	 * @param mouseY the mouse's position on the screen
	 * @param partialTick how far the frame is between two ticks, from 0 to 1
	 */
	fun render(x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float)
}
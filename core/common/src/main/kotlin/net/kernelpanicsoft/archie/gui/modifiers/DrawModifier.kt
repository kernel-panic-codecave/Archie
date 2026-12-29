package net.kernelpanicsoft.archie.gui.modifiers

import net.minecraft.client.gui.GuiGraphics

/** A modifier that draws something behind or in front of a node, such as a background. */
interface DrawModifier {
    /**
     * Draws the modifier. Call [ContentDrawScope.drawContent] where the node itself should be drawn, or it won't be.
     */
    fun ContentDrawScope.draw()
}

/**
 * Receiver scope provided to [DrawModifier.draw] containing everything needed to render
 * and position content.
 */
interface ContentDrawScope {
    /** The current [GuiGraphics] context. */
    val guiGraphics: GuiGraphics

    /** The width of the node being drawn, in pixels. */
    val width: Int

    /** The height of the node being drawn, in pixels. */
    val height: Int

    /** The absolute x coordinate of the node's top-left corner on screen. */
    val x: Int

    /** The absolute y coordinate of the node's top-left corner on screen. */
    val y: Int

    /** Draws the node and its children. */
    fun drawContent()
}

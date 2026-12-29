package net.kernelpanicsoft.archie.gui.modifiers

import net.kernelpanicsoft.archie.gui.layout.IntOffset
import net.kernelpanicsoft.archie.gui.layout.IntSize

/**
 * A modifier that changes a node's position or size, such as [padding][net.kernelpanicsoft.archie.gui.modifiers.position.PaddingModifier].
 */
interface LayoutChangingModifier {
    /** Changes the position given by the parent. */
    fun modifyPosition(offset: IntOffset): IntOffset = offset

    /**
     * Changes the size that the parent sets aside for the node, for example to include a margin.
     *
     * @param measuredSize the node's size
     * @param constraints the constraints the parent gave
     */
    fun modifyLayoutConstraints(measuredSize: IntSize, constraints: Constraints): Constraints =
        modifyInnerConstraints(constraints)

    /**
     * Changes the constraints the node is measured with, for example to leave room for padding.
     *
     * @param constraints the constraints the parent gave
     */
    fun modifyInnerConstraints(constraints: Constraints): Constraints = constraints
}
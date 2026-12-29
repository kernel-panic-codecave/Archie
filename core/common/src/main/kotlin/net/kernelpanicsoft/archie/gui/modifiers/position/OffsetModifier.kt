package net.kernelpanicsoft.archie.gui.modifiers.position

import androidx.compose.runtime.Stable
import net.kernelpanicsoft.archie.gui.layout.IntOffset
import net.kernelpanicsoft.archie.gui.modifiers.LayoutChangingModifier
import net.kernelpanicsoft.archie.gui.modifiers.Modifier

/**
 * Moves a node from where its parent placed it, without affecting the layout. Several on one node are added up.
 *
 * @property offset how far to move it, in pixels
 */
data class OffsetModifier(val offset: IntOffset) : Modifier.Element<OffsetModifier>, LayoutChangingModifier {
    override fun mergeWith(other: OffsetModifier): OffsetModifier = other

    override fun modifyPosition(offset: IntOffset): IntOffset = offset + this.offset
}

/**
 * Moves the widget without affecting the layout around it.
 *
 * @param x how far to the right, in pixels
 * @param y how far down, in pixels
 */
@Stable
fun Modifier.offset(x: Int = 0, y: Int = 0): Modifier = this then OffsetModifier(IntOffset(x, y))

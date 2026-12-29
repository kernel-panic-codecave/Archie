package net.kernelpanicsoft.archie.gui.modifiers.appearance

import androidx.compose.runtime.Stable
import net.kernelpanicsoft.archie.gui.layout.LayoutNode
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.minecraft.network.chat.Component

/**
 * Shows a tooltip. With several on one node, their lines are combined.
 *
 * @property lines the lines of the tooltip
 */
data class TooltipModifier(val lines: List<Component>) : Modifier.Element<TooltipModifier> {
    override fun mergeWith(other: TooltipModifier): TooltipModifier =
        TooltipModifier(lines + other.lines)
}

/**
 * Shows a tooltip while the mouse is on the widget. This also works in modals and other layers.
 *
 * @param lines the lines of the tooltip. With none, no tooltip is shown.
 */
@Stable
fun Modifier.tooltip(vararg lines: Component): Modifier = tooltip(lines.toList())

/** [tooltip], for lines a caller already holds as a list. */
@Stable
fun Modifier.tooltip(lines: List<Component>): Modifier =
    if (lines.isEmpty()) this else this then TooltipModifier(lines)

/**
 * The tooltip at a point, or `null`. If several nodes there have one, it's that of the innermost, or of the one in front.
 */
fun tooltipAt(node: LayoutNode, mouseX: Int, mouseY: Int): List<Component>? {
    if (!node.isBounded(mouseX, mouseY)) return null
    // Recomposition can change the children on another thread meanwhile.
    for (child in node.children.toList().asReversed()) {
        tooltipAt(child, mouseX, mouseY)?.let { return it }
    }
    var found: TooltipModifier? = null
    node.modifier.foldIn(Unit) { _, element -> if (element is TooltipModifier) found = element }
    return found?.lines
}

package net.kernelpanicsoft.archie.gui.modifiers.appearance

import androidx.compose.runtime.Stable
import net.kernelpanicsoft.archie.gui.modifiers.ContentDrawScope
import net.kernelpanicsoft.archie.gui.modifiers.DrawModifier
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.gui.util.extension.drawRectOutline

/**
 * Draws a border, below the node's content.
 *
 * @property color the colour, as ARGB
 * @property thickness the width in pixels
 */
data class BorderModifier(
    val color: Int,
    val thickness: Int,
) : Modifier.Element<BorderModifier>, DrawModifier {

    override fun mergeWith(other: BorderModifier): BorderModifier = other

    override fun ContentDrawScope.draw() {
        guiGraphics.drawRectOutline(x, y, width, height, color, thickness)
        drawContent()
    }

    override fun toString(): String =
        "BorderModifier(width=$thickness, color=#${String.format("%08X", color)})"
}

/**
 * Draws a border.
 *
 * @param thickness the width in pixels
 */
@Stable
fun Modifier.border(color: KColor, thickness: Int = 1): Modifier =
    this then BorderModifier(color.argb, thickness)

/**
 * Draws a border.
 *
 * @param color the colour, as ARGB
 * @param thickness the width in pixels
 */
@Stable
fun Modifier.border(color: Int, thickness: Int = 1): Modifier =
    this then BorderModifier(color, thickness)

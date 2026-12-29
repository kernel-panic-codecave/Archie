package net.kernelpanicsoft.archie.gui.modifiers.position

import androidx.compose.runtime.Stable
import net.kernelpanicsoft.archie.gui.layout.IntCoordinates
import net.kernelpanicsoft.archie.gui.modifiers.LayoutChangingModifier
import net.kernelpanicsoft.archie.gui.modifiers.Modifier

/** The margin on each side, in pixels. */
data class MarginValues(
    val left: Int = 0,
    val right: Int = 0,
    val top: Int = 0,
    val bottom: Int = 0,
) {
    /** Returns the top-left corner offset (left, top) as an [IntCoordinates]. */
    fun getOffset(): IntCoordinates = IntCoordinates(left, top)

    operator fun plus(other: MarginValues): MarginValues = MarginValues(
        left + other.left, right + other.right, top + other.top, bottom + other.bottom,
    )
}

/**
 * Adds space around a node. Several on one node are added up.
 *
 * @property margin the space on each side
 */
data class MarginModifier(val margin: MarginValues) : Modifier.Element<MarginModifier>, LayoutChangingModifier {
    override fun mergeWith(other: MarginModifier): MarginModifier = MarginModifier(margin + other.margin)

    /** Total horizontal margin (left + right). */
    val horizontal get() = margin.left + margin.right

    /** Total vertical margin (top + bottom). */
    val vertical get() = margin.top + margin.bottom

    override fun modifyPosition(offset: IntCoordinates): IntCoordinates = offset + margin.getOffset()

    override fun toString(): String = buildString {
        append("MarginModifier(")
        val sides = buildList {
            if (margin.left   != 0) add("left=${margin.left}")
            if (margin.right  != 0) add("right=${margin.right}")
            if (margin.top    != 0) add("top=${margin.top}")
            if (margin.bottom != 0) add("bottom=${margin.bottom}")
        }
        append(sides.joinToString(", "))
        append(")")
    }
}

/** Adds space around the widget, in pixels. */
@Stable
fun Modifier.margin(left: Int = 0, right: Int = 0, top: Int = 0, bottom: Int = 0): Modifier =
    this then MarginModifier(MarginValues(left, right, top, bottom))

/**
 * Adds space around the widget, in pixels.
 *
 * @param horizontal the space on the left and right
 * @param vertical the space at the top and bottom
 */
@Stable
fun Modifier.margin(horizontal: Int = 0, vertical: Int = 0): Modifier =
    margin(horizontal, horizontal, vertical, vertical)

/** Adds the same space on every side of the widget, in pixels. */
@Stable
fun Modifier.margin(all: Int = 0): Modifier = margin(all, all, all, all)

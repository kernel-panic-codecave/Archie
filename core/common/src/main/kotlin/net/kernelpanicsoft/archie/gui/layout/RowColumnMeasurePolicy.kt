package net.kernelpanicsoft.archie.gui.layout

import net.kernelpanicsoft.archie.gui.modifiers.Constraints
import kotlin.math.max

/**
 * Measures the children of a [Row] or [Column] one after another, each getting the space the others have left.
 *
 * @param sumWidth whether children take up width, as in a row
 * @param sumHeight whether children take up height, as in a column
 * @param arrangementSpacing the space between children, in pixels
 */
abstract class RowColumnMeasurePolicy(
    val sumWidth: Boolean = false,
    val sumHeight: Boolean = false,
    val arrangementSpacing: Int = 0,
    val propagateMinConstraints: Boolean = false,
) : MeasurePolicy {

    override fun measure(scope: MeasureScope, measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        // A minimum size is normally for the layout and not its children, which keep their own size. With
        // propagateMinConstraints they have to be as large, for content that should fill a frame.
        var remaining = if (propagateMinConstraints) constraints else constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = ArrayList<Placeable>(measurables.size)
        var widthValue = 0
        var heightValue = 0

        for (index in measurables.indices) {
            val measured = measurables[index].measure(remaining)
            placeables += measured

            if (sumWidth) widthValue += measured.width else widthValue = max(widthValue, measured.width)
            if (sumHeight) heightValue += measured.height else heightValue = max(heightValue, measured.height)

            remaining = remaining.copy(
                maxWidth  = if (sumWidth)  (remaining.maxWidth  - measured.width).coerceAtLeast(0) else remaining.maxWidth,
                maxHeight = if (sumHeight) (remaining.maxHeight - measured.height).coerceAtLeast(0) else remaining.maxHeight,
            )
        }

        val extraSpacing = (arrangementSpacing * (placeables.size - 1)).coerceAtLeast(0)
        val width = if (sumWidth) widthValue + extraSpacing else widthValue
        val height = if (sumHeight) heightValue + extraSpacing else heightValue

        return placeChildren(
            scope, measurables, placeables,
            max(width,  constraints.minWidth),
            max(height, constraints.minHeight),
        )
    }

    /**
     * Places the children.
     *
     * @param scope the node being measured
     * @param measurables the children, for reading their modifiers
     * @param placeables the children, measured
     * @param width the width of the row or column
     * @param height the height of the row or column
     */
    abstract fun placeChildren(
        scope: MeasureScope,
        measurables: List<Measurable>,
        placeables: List<Placeable>,
        width: Int,
        height: Int,
    ): MeasureResult
}

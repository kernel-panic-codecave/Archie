package net.kernelpanicsoft.archie.gui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.position.MarginModifier
import net.kernelpanicsoft.archie.gui.modifiers.position.PaddingModifier
import net.kernelpanicsoft.archie.gui.modifiers.position.PaddingValues

/**
 * Places its children next to each other.
 * ```kotlin
 * Row(horizontalArrangement = Arrangement.spacedBy(8), verticalAlignment = Alignment.CenterVertically) {
 *     Icon(ResourceLocation.withDefaultNamespace("textures/item/diamond.png"))
 *     Text(Component.literal("Diamond"))
 * }
 * ```
 *
 * @param horizontalArrangement how the children are spread, and the space between them
 * @param verticalAlignment where children lower than the row are placed
 */
@Composable
fun Row(
	modifier: Modifier = Modifier,
	horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
	verticalAlignment: Alignment.Vertical = Alignment.Top,
	content: @Composable () -> Unit
) {
	val measurePolicy = remember(horizontalArrangement, verticalAlignment) {
		RowMeasurePolicy(
			horizontalArrangement,
			verticalAlignment
		)
	}
	Layout(
		name = "Row",
		measurePolicy,
		modifier = modifier,
		content = content
	)
}

data class RowMeasurePolicy(
    private val horizontalArrangement: Arrangement.Horizontal,
    private val verticalAlignment: Alignment.Vertical,
) : RowColumnMeasurePolicy(sumWidth = true, arrangementSpacing = horizontalArrangement.spacing) {
    override fun placeChildren(scope: MeasureScope, measurables: List<Measurable>, placeables: List<Placeable>, width: Int, height: Int): MeasureResult {
		val childCount = placeables.size
		val positions = IntArray(childCount)
		val sizes = IntArray(childCount)
		for (index in 0 until childCount) {
			sizes[index] = placeables[index].width
		}

		horizontalArrangement.arrange(totalSize = width, sizes = sizes, layoutDirection = LayoutDirection.Ltr, outPositions = positions)

        return MeasureResult(width, height) {
            val inset = (scope as? LayoutNode)?.get<PaddingModifier>()?.padding
                ?: PaddingValues()
            var accumulatedOutset = 0

			for (index in 0 until childCount) {
				val child = placeables[index]
				child.placeAt(positions[index] + accumulatedOutset + inset.left, verticalAlignment.align(child.height, height) + inset.top)
				(measurables[index] as? LayoutNode)?.get<MarginModifier>()?.let { accumulatedOutset += it.horizontal }
            }
        }
    }
}
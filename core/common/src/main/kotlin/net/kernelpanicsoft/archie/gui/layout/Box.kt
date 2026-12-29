package net.kernelpanicsoft.archie.gui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import net.kernelpanicsoft.archie.gui.modifiers.Constraints
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.position.MarginModifier
import net.kernelpanicsoft.archie.gui.modifiers.position.PaddingModifier
import net.kernelpanicsoft.archie.gui.modifiers.position.PaddingValues

/**
 * Stacks its children on top of each other, the last one in front.
 * ```kotlin
 * Box(Modifier.size(100, 60), contentAlignment = Alignment.Center) {
 *     Spacer(Modifier.fillMaxSize().background(KColor.DARK_GRAY))
 *     Text(Component.literal("Centered"))
 * }
 * ```
 *
 * @param contentAlignment where children are placed
 * @param propagateMinConstraints whether children have to be at least as large as the box's minimum size, instead of
 *   keeping their own size
 */
@Composable
fun Box(
	modifier: Modifier = Modifier,
	contentAlignment: Alignment = Alignment.TopStart,
	propagateMinConstraints: Boolean = false,
	content: @Composable () -> Unit
) {
	val measurePolicy = remember(contentAlignment, propagateMinConstraints) {
		BoxMeasurePolicy(contentAlignment, propagateMinConstraints)
	}
	Layout(
		name = "Box",
		measurePolicy,
		modifier = modifier,
		content = content
	)
}

data class BoxMeasurePolicy(
    private val alignment: Alignment,
    private val propagateMin: Boolean = false,
) : RowColumnMeasurePolicy(propagateMinConstraints = propagateMin) {
    
    override fun placeChildren(scope: MeasureScope, measurables: List<Measurable>, placeables: List<Placeable>, width: Int, height: Int): MeasureResult {
        return MeasureResult(width, height) {
            val inset = (scope as? LayoutNode)?.get<PaddingModifier>()?.padding
                ?: PaddingValues()
            var accumulatedOutset = 0
            for ((index, child) in placeables.withIndex()) {
                child.placeAt(alignment.align(child.size, IntSize(width, height), LayoutDirection.Ltr) + inset.getOffset())
                (measurables[index] as? LayoutNode)?.get<MarginModifier>()?.let { accumulatedOutset += it.horizontal + it.vertical }
            }
        }
    }
}
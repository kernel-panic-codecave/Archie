package net.kernelpanicsoft.archie.gui.modifiers

import androidx.compose.runtime.Stable
import kotlin.math.roundToInt

/**
 * Limits a node's size. Use [size], [sizeIn], [width] or [height] to add one.
 *
 * @property constraints the smallest and largest size
 */
data class SizeModifier(
	val constraints: Constraints
) : Modifier.Element<SizeModifier>, LayoutChangingModifier {
	override fun mergeWith(other: SizeModifier) = with(constraints) {
		SizeModifier(
			Constraints(
				other.constraints.minWidth.coerceIn(minWidth, maxWidth),
				other.constraints.maxWidth.coerceIn(minWidth, maxWidth),
				other.constraints.minHeight.coerceIn(minHeight, maxHeight),
				other.constraints.maxHeight.coerceIn(minHeight, maxHeight),
			)
		)
	}

	override fun modifyInnerConstraints(constraints: Constraints): Constraints {
		return SizeModifier(constraints).mergeWith(this).constraints
	}
}

/**
 * Makes a node fill part of the width there is.
 *
 * @property percent the part to fill, from 0 to 1
 */
data class HorizontalFillModifier(
	val percent: Double
) : Modifier.Element<HorizontalFillModifier>, LayoutChangingModifier {
	override fun mergeWith(other: HorizontalFillModifier) = other

	override fun modifyInnerConstraints(constraints: Constraints): Constraints {
		val fillWidth = (constraints.minWidth + percent * (constraints.maxWidth - constraints.minWidth)).roundToInt()
		return constraints.copy(
			minWidth = fillWidth,
			maxWidth = fillWidth
		)
	}
}

/**
 * Makes a node fill part of the height there is.
 *
 * @property percent the part to fill, from 0 to 1
 */
data class VerticalFillModifier(
	val percent: Double
) : Modifier.Element<VerticalFillModifier>, LayoutChangingModifier {
	override fun mergeWith(other: VerticalFillModifier) = other

	override fun modifyInnerConstraints(constraints: Constraints): Constraints {
		val fillHeight =
			(constraints.minHeight + percent * (constraints.maxHeight - constraints.minHeight)).roundToInt()
		return constraints.copy(
			minHeight = fillHeight,
			maxHeight = fillHeight
		)
	}
}

/**
 * Fills the width there is, or a part of it.
 *
 * @param percent the part to fill, from 0 to 1
 */
@Stable
fun Modifier.fillMaxWidth(percent: Double = 1.0) = then(HorizontalFillModifier(percent))

/**
 * Fills the height there is, or a part of it.
 *
 * @param percent the part to fill, from 0 to 1
 */
@Stable
fun Modifier.fillMaxHeight(percent: Double = 1.0) = then(VerticalFillModifier(percent))

/**
 * Fills the space there is, or a part of it.
 *
 * @param percent the part to fill in each direction, from 0 to 1
 */
@Stable
fun Modifier.fillMaxSize(percent: Double = 1.0) = then(HorizontalFillModifier(percent)).then(VerticalFillModifier(percent))

/** Limits the size, in pixels. */
@Stable
fun Modifier.sizeIn(
	minWidth: Int = 0,
	maxWidth: Int = Integer.MAX_VALUE,
	minHeight: Int = 0,
	maxHeight: Int = Integer.MAX_VALUE,
) = then(SizeModifier(Constraints(minWidth, maxWidth, minHeight, maxHeight)))

/** Sets an exact fixed size of [width] × [height] pixels. */
@Stable
fun Modifier.size(width: Int, height: Int) = sizeIn(width, width, height, height)

/** Sets an exact fixed square size of [size] × [size] pixels. */
@Stable
fun Modifier.size(size: Int) = size(size, size)

/** Sets an exact fixed width of [width] pixels (height unconstrained). */
@Stable
fun Modifier.width(width: Int) = sizeIn(width, width, 0, Integer.MAX_VALUE)

/** Sets an exact fixed height of [height] pixels (width unconstrained). */
@Stable
fun Modifier.height(height: Int) = sizeIn(0, Integer.MAX_VALUE, height, height)
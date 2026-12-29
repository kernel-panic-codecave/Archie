/*
 * Copyright 2019 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.kernelpanicsoft.archie.gui.layout

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import kotlin.math.roundToInt

/**
 * Where something is placed within a larger space.
 *
 * @see AbsoluteAlignment
 * @see BiasAlignment
 * @see BiasAbsoluteAlignment
 */
@Stable
fun interface Alignment {
	/** The position of a box of [size] within [space], from the top left. It can be partly or completely outside. */
	fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset

	/** Where something is placed horizontally within a wider space. */
	@Stable
	fun interface Horizontal {
		/** The position of a box [size] wide within [space], from the left. It can be partly or completely outside. */
		fun align(size: Int, space: Int, layoutDirection: LayoutDirection): Int
	}

	/** Where something is placed vertically within a taller space. */
	@Stable
	fun interface Vertical {
		/** The position of a box [size] high within [space], from the top. It can be partly or completely outside. */
		fun align(size: Int, space: Int): Int
	}

	/**
	 * A collection of common [Alignment]s aware of layout direction.
	 */
	companion object {
		// 2D Alignments.
		@Stable
		val TopStart: Alignment = BiasAlignment(-1f, -1f)
		@Stable
		val TopCenter: Alignment = BiasAlignment(0f, -1f)
		@Stable
		val TopEnd: Alignment = BiasAlignment(1f, -1f)
		@Stable
		val CenterStart: Alignment = BiasAlignment(-1f, 0f)
		@Stable
		val Center: Alignment = BiasAlignment(0f, 0f)
		@Stable
		val CenterEnd: Alignment = BiasAlignment(1f, 0f)
		@Stable
		val BottomStart: Alignment = BiasAlignment(-1f, 1f)
		@Stable
		val BottomCenter: Alignment = BiasAlignment(0f, 1f)
		@Stable
		val BottomEnd: Alignment = BiasAlignment(1f, 1f)

		// 1D Alignment.Verticals.
		@Stable
		val Top: Vertical = BiasAlignment.Vertical(-1f)
		@Stable
		val CenterVertically: Vertical = BiasAlignment.Vertical(0f)
		@Stable
		val Bottom: Vertical = BiasAlignment.Vertical(1f)

		// 1D Alignment.Horizontals.
		@Stable
		val Start: Horizontal = BiasAlignment.Horizontal(-1f)
		@Stable
		val CenterHorizontally: Horizontal = BiasAlignment.Horizontal(0f)
		@Stable
		val End: Horizontal = BiasAlignment.Horizontal(1f)
	}
}

/**
 * A collection of common [Alignment]s unaware of the layout direction.
 */
object AbsoluteAlignment {
	// 2D AbsoluteAlignments.
	@Stable
	val TopLeft: Alignment = BiasAbsoluteAlignment(-1f, -1f)

	@Stable
	val TopRight: Alignment = BiasAbsoluteAlignment(1f, -1f)

	@Stable
	val CenterLeft: Alignment = BiasAbsoluteAlignment(-1f, 0f)

	@Stable
	val CenterRight: Alignment = BiasAbsoluteAlignment(1f, 0f)

	@Stable
	val BottomLeft: Alignment = BiasAbsoluteAlignment(-1f, 1f)

	@Stable
	val BottomRight: Alignment = BiasAbsoluteAlignment(1f, 1f)

	// 1D BiasAbsoluteAlignment.Horizontals.
	@Stable
	val Left: Alignment.Horizontal = BiasAbsoluteAlignment.Horizontal(-1f)

	@Stable
	val Right: Alignment.Horizontal = BiasAbsoluteAlignment.Horizontal(1f)
}

/**
 * An [Alignment] given as numbers: -1 for the start or top, 0 for the centre, and 1 for the end or bottom. Values in
 * between work too. Beyond that range, the box is partly or completely outside the space.
 *
 * @see BiasAbsoluteAlignment
 */
@Immutable
data class BiasAlignment(
	val horizontalBias: Float,
	val verticalBias: Float
) : Alignment {
	override fun align(
		size: IntSize,
		space: IntSize,
		layoutDirection: LayoutDirection
	): IntOffset {
		// Convert to Px first and only round at the end, to avoid rounding twice while calculating
		// the new positions
		val centerX = (space.width - size.width).toFloat() / 2f
		val centerY = (space.height - size.height).toFloat() / 2f
		val resolvedHorizontalBias = if (layoutDirection == LayoutDirection.Ltr) {
			horizontalBias
		} else {
			-1 * horizontalBias
		}

		val x = centerX * (1 + resolvedHorizontalBias)
		val y = centerY * (1 + verticalBias)
		return IntOffset(x.roundToInt(), y.roundToInt())
	}

	/**
	 * An [Alignment.Horizontal] given as a number: -1 for the start, 0 for the centre and 1 for the end. See
	 * [BiasAlignment].
	 */
	@Immutable
	data class Horizontal(private val bias: Float) : Alignment.Horizontal {
		override fun align(size: Int, space: Int, layoutDirection: LayoutDirection): Int {
			// Convert to Px first and only round at the end, to avoid rounding twice while
			// calculating the new positions
			val center = (space - size).toFloat() / 2f
			val resolvedBias = if (layoutDirection == LayoutDirection.Ltr) bias else -1 * bias
			return (center * (1 + resolvedBias)).roundToInt()
		}
	}

	/**
	 * An [Alignment.Vertical] given as a number: -1 for the top, 0 for the centre and 1 for the bottom. See
	 * [BiasAlignment].
	 */
	@Immutable
	data class Vertical(private val bias: Float) : Alignment.Vertical {
		override fun align(size: Int, space: Int): Int {
			// Convert to Px first and only round at the end, to avoid rounding twice while
			// calculating the new positions
			val center = (space - size).toFloat() / 2f
			return (center * (1 + bias)).roundToInt()
		}
	}
}

/**
 * Like [BiasAlignment], but -1 is always the left and 1 the right, whatever the layout direction.
 *
 * @see AbsoluteAlignment
 */
@Immutable
data class BiasAbsoluteAlignment(
	private val horizontalBias: Float,
	private val verticalBias: Float
) : Alignment {
	/** The position of a box of [size] within [space]. Not mirrored for right-to-left layouts. */
	override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
		// Convert to Px first and only round at the end, to avoid rounding twice while calculating
		// the new positions
		val remaining = IntSize(space.width - size.width, space.height - size.height)
		val centerX = remaining.width.toFloat() / 2f
		val centerY = remaining.height.toFloat() / 2f

		val x = centerX * (1 + horizontalBias)
		val y = centerY * (1 + verticalBias)
		return IntOffset(x.roundToInt(), y.roundToInt())
	}

	/** Like [BiasAlignment.Horizontal], but -1 is always the left and 1 the right, whatever the layout direction. */
	@Immutable
	data class Horizontal(private val bias: Float) : Alignment.Horizontal {
		/** The position of a box [size] wide within [space]. Not mirrored for right-to-left layouts. */
		override fun align(size: Int, space: Int, layoutDirection: LayoutDirection): Int {
			// Convert to Px first and only round at the end, to avoid rounding twice while
			// calculating the new positions
			val center = (space - size).toFloat() / 2f
			return (center * (1 + bias)).roundToInt()
		}
	}
}
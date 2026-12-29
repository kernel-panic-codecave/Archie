package net.kernelpanicsoft.archie.gui.layout

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * How the children of a [Row] or [Column] are spread along its direction.
 *
 * Rows:
 * ![Row arrangements](https://developer.android.com/images/reference/androidx/compose/foundation/layout/row_arrangement_visualization.gif)
 *
 * Columns:
 * ![Column arrangements](https://developer.android.com/images/reference/androidx/compose/foundation/layout/column_arrangement_visualization.gif)
 */
@Immutable
object Arrangement {
	/** How the children of a [Row] are spread. */
	@Stable
	interface Horizontal {
		/**
		 * Spacing that should be added between any two adjacent layout children.
		 */
		val spacing get() = 0

		/**
		 * Works out where the children go.
		 *
		 * @param totalSize the space there is, in pixels
		 * @param sizes the width of each child, in pixels
		 * @param layoutDirection the parent's layout direction
		 * @param outPositions filled with the position of each child from the left, in pixels
		 */
		fun arrange(
			totalSize: Int,
			sizes: IntArray,
			layoutDirection: LayoutDirection,
			outPositions: IntArray
		)
	}

	/** How the children of a [Column] are spread. */
	@Stable
	interface Vertical {
		/**
		 * Spacing that should be added between any two adjacent layout children.
		 */
		val spacing get() = 0.dp

		/**
		 * Works out where the children go.
		 *
		 * @param totalSize the space there is, in pixels
		 * @param sizes the height of each child, in pixels
		 * @param outPositions filled with the position of each child from the top, in pixels
		 */
		fun arrange(
			totalSize: Int,
			sizes: IntArray,
			outPositions: IntArray
		)
	}

	/** An arrangement for both [Row] and [Column]. */
	@Stable
	interface HorizontalOrVertical : Horizontal, Vertical {
		/**
		 * Spacing that should be added between any two adjacent layout children.
		 */
		override val spacing: Dp get() = 0.dp
	}

	/** At the start: `123####`, or `####321` in right-to-left layouts. */
	@Stable
	val Start = object : Horizontal {
		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			layoutDirection: LayoutDirection,
			outPositions: IntArray
		) = if (layoutDirection == LayoutDirection.Ltr) {
			placeLeftOrTop(sizes, outPositions, reverseInput = false)
		} else {
			placeRightOrBottom(totalSize, sizes, outPositions, reverseInput = true)
		}

		override fun toString() = "Arrangement#Start"
	}

	/** At the end: `####123`, or `321####` in right-to-left layouts. */
	@Stable
	val End = object : Horizontal {
		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			layoutDirection: LayoutDirection,
			outPositions: IntArray
		) = if (layoutDirection == LayoutDirection.Ltr) {
			placeRightOrBottom(totalSize, sizes, outPositions, reverseInput = false)
		} else {
			placeLeftOrTop(sizes, outPositions, reverseInput = true)
		}

		override fun toString() = "Arrangement#End"
	}

	/** At the top: `123####`. */
	@Stable
	val Top = object : Vertical {
		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			outPositions: IntArray
		) = placeLeftOrTop(sizes, outPositions, reverseInput = false)

		override fun toString() = "Arrangement#Top"
	}

	/** At the bottom: `####123`. */
	@Stable
	val Bottom = object : Vertical {
		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			outPositions: IntArray
		) = placeRightOrBottom(totalSize, sizes, outPositions, reverseInput = false)

		override fun toString() = "Arrangement#Bottom"
	}

	/**
	 * Place children such that they are as close as possible to the middle of the main axis.
	 * Visually: ##123## for LTR and ##321## for RTL.
	 */
	@Stable
	val Center = object : HorizontalOrVertical {
		override val spacing = 0.dp

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			layoutDirection: LayoutDirection,
			outPositions: IntArray
		) = if (layoutDirection == LayoutDirection.Ltr) {
			placeCenter(totalSize, sizes, outPositions, reverseInput = false)
		} else {
			placeCenter(totalSize, sizes, outPositions, reverseInput = true)
		}

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			outPositions: IntArray
		) = placeCenter(totalSize, sizes, outPositions, reverseInput = false)

		override fun toString() = "Arrangement#Center"
	}

	/** The same space between children and at both ends: `#1#2#3#`. */
	@Stable
	val SpaceEvenly = object : HorizontalOrVertical {
		override val spacing = 0.dp

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			layoutDirection: LayoutDirection,
			outPositions: IntArray
		) = if (layoutDirection == LayoutDirection.Ltr) {
			placeSpaceEvenly(totalSize, sizes, outPositions, reverseInput = false)
		} else {
			placeSpaceEvenly(totalSize, sizes, outPositions, reverseInput = true)
		}

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			outPositions: IntArray
		) = placeSpaceEvenly(totalSize, sizes, outPositions, reverseInput = false)

		override fun toString() = "Arrangement#SpaceEvenly"
	}

	/** The same space between children and none at the ends: `1##2##3`. */
	@Stable
	val SpaceBetween = object : HorizontalOrVertical {
		override val spacing = 0.dp

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			layoutDirection: LayoutDirection,
			outPositions: IntArray
		) = if (layoutDirection == LayoutDirection.Ltr) {
			placeSpaceBetween(totalSize, sizes, outPositions, reverseInput = false)
		} else {
			placeSpaceBetween(totalSize, sizes, outPositions, reverseInput = true)
		}

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			outPositions: IntArray
		) = placeSpaceBetween(totalSize, sizes, outPositions, reverseInput = false)

		override fun toString() = "Arrangement#SpaceBetween"
	}

	/** The same space between children and half of it at the ends: `#1##2##3#`. */
	@Stable
	val SpaceAround = object : HorizontalOrVertical {
		override val spacing = 0.dp

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			layoutDirection: LayoutDirection,
			outPositions: IntArray
		) = if (layoutDirection == LayoutDirection.Ltr) {
			placeSpaceAround(totalSize, sizes, outPositions, reverseInput = false)
		} else {
			placeSpaceAround(totalSize, sizes, outPositions, reverseInput = true)
		}

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			outPositions: IntArray
		) = placeSpaceAround(totalSize, sizes, outPositions, reverseInput = false)

		override fun toString() = "Arrangement#SpaceAround"
	}

	/** A fixed [space] between children. If it's negative, they overlap. */
	@Stable
	fun spacedBy(space: Dp): HorizontalOrVertical =
		SpacedAligned(space, true) { size, layoutDirection ->
			Alignment.Start.align(0, size, layoutDirection)
		}

	/**
	 * A fixed [space] between children. If it's negative, they overlap.
	 *
	 * @param alignment where the children are placed if there's room left
	 */
	@Stable
	fun spacedBy(space: Dp, alignment: Alignment.Horizontal): Horizontal =
		SpacedAligned(space, true) { size, layoutDirection ->
			alignment.align(0, size, layoutDirection)
		}

	/**
	 * A fixed [space] between children. If it's negative, they overlap.
	 *
	 * @param alignment where the children are placed if there's room left
	 */
	@Stable
	fun spacedBy(space: Dp, alignment: Alignment.Vertical): Vertical =
		SpacedAligned(space, false) { size, _ -> alignment.align(0, size) }

	/** Children next to each other, placed together by [alignment]. */
	@Stable
	fun aligned(alignment: Alignment.Horizontal): Horizontal =
		SpacedAligned(0.dp, true) { size, layoutDirection ->
			alignment.align(0, size, layoutDirection)
		}

	/** Children below each other, placed together by [alignment]. */
	@Stable
	fun aligned(alignment: Alignment.Vertical): Vertical =
		SpacedAligned(0.dp, false) { size, _ -> alignment.align(0, size) }

	@Immutable
	object Absolute {
		/** At the left, in the order they're composed even in right-to-left layouts: `123####`. */
		@Stable
		val Left = object : Horizontal {
			override fun arrange(
				totalSize: Int,
				sizes: IntArray,
				layoutDirection: LayoutDirection,
				outPositions: IntArray
			) = placeLeftOrTop(sizes, outPositions, reverseInput = false)

			override fun toString() = "AbsoluteArrangement#Left"
		}

		/** In the middle, in the order they're composed even in right-to-left layouts: `##123##`. */
		@Stable
		val Center = object : Horizontal {
			override fun arrange(
				totalSize: Int,
				sizes: IntArray,
				layoutDirection: LayoutDirection,
				outPositions: IntArray
			) = placeCenter(totalSize, sizes, outPositions, reverseInput = false)

			override fun toString() = "AbsoluteArrangement#Center"
		}

		/** At the right, in the order they're composed even in right-to-left layouts: `####123`. */
		@Stable
		val Right = object : Horizontal {
			override fun arrange(
				totalSize: Int,
				sizes: IntArray,
				layoutDirection: LayoutDirection,
				outPositions: IntArray
			) = placeRightOrBottom(totalSize, sizes, outPositions, reverseInput = false)

			override fun toString() = "AbsoluteArrangement#Right"
		}

		/** Like [Arrangement.SpaceBetween], but in the order they're composed even in right-to-left layouts. */
		@Stable
		val SpaceBetween = object : Horizontal {
			override fun arrange(
				totalSize: Int,
				sizes: IntArray,
				layoutDirection: LayoutDirection,
				outPositions: IntArray
			) = placeSpaceBetween(totalSize, sizes, outPositions, reverseInput = false)

			override fun toString() = "AbsoluteArrangement#SpaceBetween"
		}

		/** Like [Arrangement.SpaceEvenly], but in the order they're composed even in right-to-left layouts. */
		@Stable
		val SpaceEvenly = object : Horizontal {
			override fun arrange(
				totalSize: Int,
				sizes: IntArray,
				layoutDirection: LayoutDirection,
				outPositions: IntArray
			) = placeSpaceEvenly(totalSize, sizes, outPositions, reverseInput = false)

			override fun toString() = "AbsoluteArrangement#SpaceEvenly"
		}

		/** Like [Arrangement.SpaceAround], but in the order they're composed even in right-to-left layouts. */
		@Stable
		val SpaceAround = object : Horizontal {
			override fun arrange(
				totalSize: Int,
				sizes: IntArray,
				layoutDirection: LayoutDirection,
				outPositions: IntArray
			) = placeSpaceAround(totalSize, sizes, outPositions, reverseInput = false)

			override fun toString() = "AbsoluteArrangement#SpaceAround"
		}

		/** Like [Arrangement.spacedBy], but in the order they're composed even in right-to-left layouts. */
		@Stable
		fun spacedBy(space: Dp): HorizontalOrVertical =
			SpacedAligned(space, false, null)

		/**
		 * Like [Arrangement.spacedBy], but in the order they're composed even in right-to-left layouts.
		 *
		 * @param alignment where the children are placed if there's room left
		 */
		@Stable
		fun spacedBy(space: Dp, alignment: Alignment.Horizontal): Horizontal =
			SpacedAligned(space, false) { size, layoutDirection ->
				alignment.align(0, size, layoutDirection)
			}

		/**
		 * Like [Arrangement.spacedBy].
		 *
		 * @param alignment where the children are placed if there's room left
		 */
		@Stable
		fun spacedBy(space: Dp, alignment: Alignment.Vertical): Vertical =
			SpacedAligned(space, false) { size, _ -> alignment.align(0, size) }

		/** Like [Arrangement.aligned], but in the order they're composed even in right-to-left layouts. */
		@Stable
		fun aligned(alignment: Alignment.Horizontal): Horizontal =
			SpacedAligned(0.dp, false) { size, layoutDirection ->
				alignment.align(0, size, layoutDirection)
			}
	}

	/**
	 * Arrangement with spacing between adjacent children and alignment for the spaced group.
	 * Should not be instantiated directly, use [spacedBy] instead.
	 */
	@Immutable
	internal data class SpacedAligned(
		val space: Dp,
		val rtlMirror: Boolean,
		val alignment: ((Int, LayoutDirection) -> Int)?
	) : HorizontalOrVertical {

		override val spacing = space

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			layoutDirection: LayoutDirection,
			outPositions: IntArray
		) {
			if (sizes.isEmpty()) return
			val spacePx = space

			var occupied = 0
			var lastSpace = 0
			val reversed = rtlMirror && layoutDirection == LayoutDirection.Rtl
			sizes.forEachIndexed(reversed) { index, it ->
				outPositions[index] = min(occupied, totalSize - it)
				lastSpace = min(spacePx, totalSize - outPositions[index] - it)
				occupied = outPositions[index] + it + lastSpace
			}
			occupied -= lastSpace

			if (alignment != null && occupied < totalSize) {
				val groupPosition = alignment.invoke(totalSize - occupied, layoutDirection)
				for (index in outPositions.indices) {
					outPositions[index] += groupPosition
				}
			}
		}

		override fun arrange(
			totalSize: Int,
			sizes: IntArray,
			outPositions: IntArray
		) = arrange(totalSize, sizes, LayoutDirection.Ltr, outPositions)

		override fun toString() =
			"${if (rtlMirror) "" else "Absolute"}Arrangement#spacedAligned($space, $alignment)"
	}

	internal fun placeRightOrBottom(
		totalSize: Int,
		size: IntArray,
		outPosition: IntArray,
		reverseInput: Boolean
	) {
		val consumedSize = size.fold(0) { a, b -> a + b }
		var current = totalSize - consumedSize
		size.forEachIndexed(reverseInput) { index, it ->
			outPosition[index] = current
			current += it
		}
	}

	internal fun placeLeftOrTop(size: IntArray, outPosition: IntArray, reverseInput: Boolean) {
		var current = 0
		size.forEachIndexed(reverseInput) { index, it ->
			outPosition[index] = current
			current += it
		}
	}

	internal fun placeCenter(
		totalSize: Int,
		size: IntArray,
		outPosition: IntArray,
		reverseInput: Boolean
	) {
		val consumedSize = size.fold(0) { a, b -> a + b }
		var current = (totalSize - consumedSize).toFloat() / 2
		size.forEachIndexed(reverseInput) { index, it ->
			outPosition[index] = current.roundToInt()
			current += it.toFloat()
		}
	}

	internal fun placeSpaceEvenly(
		totalSize: Int,
		size: IntArray,
		outPosition: IntArray,
		reverseInput: Boolean
	) {
		val consumedSize = size.fold(0) { a, b -> a + b }
		val gapSize = (totalSize - consumedSize).toFloat() / (size.size + 1)
		var current = gapSize
		size.forEachIndexed(reverseInput) { index, it ->
			outPosition[index] = current.roundToInt()
			current += it.toFloat() + gapSize
		}
	}

	internal fun placeSpaceBetween(
		totalSize: Int,
		size: IntArray,
		outPosition: IntArray,
		reverseInput: Boolean
	) {
		if (size.isEmpty()) return

		val consumedSize = size.fold(0) { a, b -> a + b }
		val noOfGaps = maxOf(size.lastIndex, 1)
		val gapSize = (totalSize - consumedSize).toFloat() / noOfGaps

		var current = 0f
		if (reverseInput && size.size == 1) {
			// If the layout direction is right-to-left and there is only one gap,
			// we start current with the gap size. That forces the single item to be right-aligned.
			current = gapSize
		}
		size.forEachIndexed(reverseInput) { index, it ->
			outPosition[index] = current.roundToInt()
			current += it.toFloat() + gapSize
		}
	}

	internal fun placeSpaceAround(
		totalSize: Int,
		size: IntArray,
		outPosition: IntArray,
		reverseInput: Boolean
	) {
		val consumedSize = size.fold(0) { a, b -> a + b }
		val gapSize = if (size.isNotEmpty()) {
			(totalSize - consumedSize).toFloat() / size.size
		} else {
			0f
		}
		var current = gapSize / 2
		size.forEachIndexed(reverseInput) { index, it ->
			outPosition[index] = current.roundToInt()
			current += it.toFloat() + gapSize
		}
	}

	private inline fun IntArray.forEachIndexed(reversed: Boolean, action: (Int, Int) -> Unit) {
		if (!reversed) {
			forEachIndexed(action)
		} else {
			for (i in (size - 1) downTo 0) {
				action(i, get(i))
			}
		}
	}
}
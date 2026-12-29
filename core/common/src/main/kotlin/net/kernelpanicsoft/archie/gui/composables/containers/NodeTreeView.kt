package net.kernelpanicsoft.archie.gui.composables.containers

import net.kernelpanicsoft.archie.gui.modifiers.input.MouseButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mojang.blaze3d.systems.RenderSystem
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.Placeable
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Constraints
import net.kernelpanicsoft.archie.gui.modifiers.input.PointerEventType
import net.kernelpanicsoft.archie.gui.modifiers.input.onDrag
import net.kernelpanicsoft.archie.gui.modifiers.input.onPointerEvent
import net.kernelpanicsoft.archie.gui.modifiers.onGloballyPositioned
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.kernelpanicsoft.archie.gui.util.extension.pose
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.client.renderer.RenderType
import net.minecraft.resources.ResourceLocation
import org.joml.AxisAngle4f
import org.joml.Quaternionf
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val DEFAULT_COLUMN_GAP = 26
private const val DEFAULT_ROW_GAP = 6
private const val DEFAULT_LINE_THICKNESS = 1
private const val DEFAULT_LINE_COLOR = 0xFF808080.toInt()
private const val ARROWHEAD_SIZE = 3
private const val DOT_LENGTH = 2
private const val DASH_LENGTH = 5
private const val FALLBACK_ROW_HEIGHT = 12
private const val FLOW_PERIOD_MS = 800L
private const val FLOW_DASH_LENGTH = 4
private const val FLOW_GAP_LENGTH = 4
private const val FLOW_PATTERN_PERIOD = FLOW_DASH_LENGTH + FLOW_GAP_LENGTH
private const val WAVE_PERIOD_MS = 1400L
private const val WAVE_SEGMENT_LENGTH = 4
private const val WAVE_AMPLITUDE = 1.5
private const val DETOUR_MARGIN = 10
private const val BLINK_PERIOD_MS = 1200L
private const val BLINK_MIN_ALPHA = 0.35f
private const val DISABLED_GRAY = 0.55f
private const val STUB_ANGLE_OFFSET = 5
private const val SPLINE_CORNER_RADIUS = 8f
private const val SPLINE_CORNER_SAMPLES = 8

/** How [NodeTreeView] draws the connector between a node and its parent. */
enum class ConnectorStyle {
	/** A solid line. The default. */
	SOLID,

	/** A finely dotted elbow line. */
	DOTTED,

	/** A coarser dashed elbow line. */
	DASHED,

	/** A solid elbow line ending in an arrowhead pointing into the parent. */
	ARROW,

	/** Short wavy ends that don't meet. Always drawn without [ConnectorAnimation]. */
	DISCONNECTED,
}

/** How [NodeTreeView] animates the connector between a node and its parent over time. Layered on top of [ConnectorStyle], except [ConnectorStyle.DISCONNECTED], which ignores this. */
enum class ConnectorAnimation {
	/** No animation. */
	NONE,

	/** A repeating dash pattern marches from child to parent over a dim full-length base line. */
	FLOWING,
}

/** The path a connector takes. */
enum class ConnectorShape {
	/** Straight lines with square corners. The default. */
	ELBOW,

	/** The same waypoints, with each corner replaced by a circular arc (see [roundOrthogonalPolyline]). */
	SPLINE,
}

/** An effect on a node itself. */
enum class NodeAnimation {
	/** No effect. */
	NONE,

	/** Fades in and out, e.g. for something that's available. */
	BLINKING,

	/** Greyed out, e.g. for something that isn't available. */
	DISABLED,
}

/** Which end of a connector [ConnectorStyle.ARROW]'s arrowhead points into. Purely cosmetic; doesn't affect layout. */
enum class ConnectorDirection {
	/** Points at the parent. The default. */
	CHILD_TO_PARENT,

	/** Points into the child. */
	PARENT_TO_CHILD,
}

/** The side the roots are on. */
enum class RootAlignment {
	/** Every root sits at the leftmost column, descendants extending rightward. The default. */
	START,

	/** Every root sits at the rightmost column, descendants extending leftward. */
	END,
}

/** One of the four axis-aligned directions an arrowhead ([drawArrowhead]) or elbow leg can point. */
private enum class ArrowDirection { LEFT, RIGHT, UP, DOWN }

/**
 * A node in the layout. [parents] has every connection into it and [hiddenParentCount] how many of its declared
 * parents aren't in the forest. Whether it's visible isn't kept here, since that can change at any time.
 */
private class FlatNode<T>(val node: T) {
	val parents: MutableList<Int> = mutableListOf()
	var depth: Int = 0
	var hiddenParentCount: Int = 0
}

/**
 * Turns the forest into a list of nodes with their connections and depth.
 *
 * A node's depth is one more than that of its deepest parent. Hidden nodes are included, so that hiding one
 * doesn't change the layout.
 *
 * @param parentsOf more connections, from child to parent. Parents that aren't reached through [children] are
 *   only counted, in [FlatNode.hiddenParentCount].
 * @param dedupe whether a node reached more than once, going by [key], is only added once
 */
private fun <T> layoutForest(roots: List<T>, children: (T) -> List<T>, parentsOf: ((T) -> List<T>)?, dedupe: Boolean, key: (T) -> Any?): List<FlatNode<T>> {
	val flat = mutableListOf<FlatNode<T>>()
	val indexByKey = HashMap<Any?, Int>()

	fun visit(node: T, parentIndex: Int?) {
		val existingIndex = if (dedupe) indexByKey[key(node)] else null
		if (existingIndex != null) {
			if (parentIndex != null && parentIndex !in flat[existingIndex].parents) flat[existingIndex].parents += parentIndex
			return
		}
		val myIndex = flat.size
		flat += FlatNode(node)
		if (dedupe) indexByKey[key(node)] = myIndex
		if (parentIndex != null) flat[myIndex].parents += parentIndex
		for (child in children(node)) visit(child, myIndex)
	}
	for (root in roots) visit(root, null)

	if (parentsOf != null) {
		for (i in flat.indices) {
			for (declaredParent in parentsOf(flat[i].node)) {
				val parentIndex = indexByKey[key(declaredParent)]
				if (parentIndex == null) {
					flat[i].hiddenParentCount++
					continue
				}
				if (parentIndex != i && parentIndex !in flat[i].parents) flat[i].parents += parentIndex
			}
		}
	}

	// The connections from parent to child, for the sort below.
	val childrenOf = List(flat.size) { mutableListOf<Int>() }
	for (i in flat.indices) for (p in flat[i].parents) childrenOf[p] += i

	// A depth-first search finishes with a node only after everything below it, so the reverse of that order
	// has parents before their children.
	val topoVisited = BooleanArray(flat.size)
	val topoOrder = IntArray(flat.size)
	var topoCursor = flat.size
	fun topoVisit(i: Int) {
		if (topoVisited[i]) return
		topoVisited[i] = true
		for (child in childrenOf[i]) topoVisit(child)
		topoOrder[--topoCursor] = i
	}
	for (i in flat.indices) topoVisit(i)

	for (i in topoOrder) for (p in flat[i].parents) flat[i].depth = maxOf(flat[i].depth, flat[p].depth + 1)

	return flat
}

/**
 * Gives each node a row. A leaf gets the next free one, and a parent is centred on its children. Trees are
 * stacked below each other.
 */
private fun <T> assignRows(flat: List<FlatNode<T>>, ownedChildren: List<List<Int>>): FloatArray {
	val rows = FloatArray(flat.size)
	var nextLeafRow = 0
	fun visit(index: Int) {
		val kids = ownedChildren[index]
		if (kids.isEmpty()) {
			rows[index] = (nextLeafRow++).toFloat()
			return
		}
		for (kid in kids) visit(kid)
		rows[index] = (rows[kids.first()] + rows[kids.last()]) / 2f
	}
	for (i in flat.indices) if (flat[i].parents.isEmpty()) visit(i)
	return rows
}

/**
 * Draws a horizontal or vertical line, with dashes if [style] or the animation calls for them.
 *
 * @param animPhase how far the animation is, from 0 to 1
 */
private fun drawSegment(guiGraphics: GuiGraphics, x1: Int, y1: Int, x2: Int, y2: Int, thickness: Int, color: Int, style: ConnectorStyle, animation: ConnectorAnimation, animPhase: Float) {
	val horizontal = y1 == y2
	if (animation == ConnectorAnimation.FLOWING) {
		drawFlowingSegment(guiGraphics, x1, y1, x2, y2, thickness, color, horizontal, animPhase)
		return
	}

	if (style == ConnectorStyle.SOLID || style == ConnectorStyle.ARROW) {
		if (horizontal) guiGraphics.fill(minOf(x1, x2), y1, maxOf(x1, x2), y1 + thickness, color)
		else guiGraphics.fill(x1, minOf(y1, y2), x1 + thickness, maxOf(y1, y2), color)
		return
	}

	val dashLength = if (style == ConnectorStyle.DOTTED) DOT_LENGTH else DASH_LENGTH
	val length = if (horizontal) abs(x2 - x1) else abs(y2 - y1)
	val dir = if (horizontal) (if (x2 >= x1) 1 else -1) else (if (y2 >= y1) 1 else -1)
	val start = if (horizontal) x1 else y1
	var pos = 0
	while (pos < length) {
		val segStart = start + dir * pos
		val segEnd = start + dir * minOf(pos + dashLength, length)
		if (horizontal) guiGraphics.fill(minOf(segStart, segEnd), y1, maxOf(segStart, segEnd), y1 + thickness, color)
		else guiGraphics.fill(x1, minOf(segStart, segEnd), x1 + thickness, maxOf(segStart, segEnd), color)
		pos += dashLength * 2
	}
}

/** Draws a line for [ConnectorAnimation.FLOWING]: a dim one with dashes moving along it. */
private fun drawFlowingSegment(guiGraphics: GuiGraphics, x1: Int, y1: Int, x2: Int, y2: Int, thickness: Int, color: Int, horizontal: Boolean, animPhase: Float) {
	val dimColor = dimAlpha(color, 0.35f)
	if (horizontal) guiGraphics.fill(minOf(x1, x2), y1, maxOf(x1, x2), y1 + thickness, dimColor)
	else guiGraphics.fill(x1, minOf(y1, y2), x1 + thickness, maxOf(y1, y2), dimColor)

	val length = if (horizontal) abs(x2 - x1) else abs(y2 - y1)
	if (length <= 0) return
	val dir = if (horizontal) (if (x2 >= x1) 1 else -1) else (if (y2 >= y1) 1 else -1)
	val start = if (horizontal) x1 else y1
	// Adding the shift moves the dashes towards x2/y2, where the arrow is.
	val shift = (animPhase * FLOW_PATTERN_PERIOD).toInt().mod(FLOW_PATTERN_PERIOD)
	var pos = shift - FLOW_PATTERN_PERIOD
	while (pos < length) {
		val dashStart = maxOf(pos, 0)
		val dashEnd = minOf(pos + FLOW_DASH_LENGTH, length)
		if (dashEnd > dashStart) {
			val segStart = start + dir * dashStart
			val segEnd = start + dir * dashEnd
			if (horizontal) guiGraphics.fill(minOf(segStart, segEnd), y1, maxOf(segStart, segEnd), y1 + thickness, color)
			else guiGraphics.fill(x1, minOf(segStart, segEnd), x1 + thickness, maxOf(segStart, segEnd), color)
		}
		pos += FLOW_PATTERN_PERIOD
	}
}

/** [color] with its alpha multiplied by [factor]. */
private fun dimAlpha(color: Int, factor: Float): Int {
	val alpha = ((color ushr 24) and 0xFF)
	val dimmed = (alpha * factor).roundToInt().coerceIn(0, 255)
	return (dimmed shl 24) or (color and 0x00FFFFFF)
}

/** The direction of a horizontal or vertical line. */
private fun directionOf(x1: Int, y1: Int, x2: Int, y2: Int): ArrowDirection = when {
	x2 > x1 -> ArrowDirection.RIGHT
	x2 < x1 -> ArrowDirection.LEFT
	y2 > y1 -> ArrowDirection.DOWN
	else -> ArrowDirection.UP
}

/** Moves a point back by [size] against [direction], so that a line ends where its arrowhead begins. */
private fun pullBack(x: Int, y: Int, direction: ArrowDirection, size: Int): IntArray = when (direction) {
	ArrowDirection.RIGHT -> intArrayOf(x - size, y)
	ArrowDirection.LEFT -> intArrayOf(x + size, y)
	ArrowDirection.DOWN -> intArrayOf(x, y - size)
	ArrowDirection.UP -> intArrayOf(x, y + size)
}

/** Draws an arrowhead with its tip at a point. */
private fun drawArrowhead(guiGraphics: GuiGraphics, tipX: Int, tipY: Int, size: Int, color: Int, direction: ArrowDirection) {
	for (i in 0 until size) {
		val half = size - i
		when (direction) {
			ArrowDirection.RIGHT -> guiGraphics.fill(tipX - size + i, tipY - half, tipX - size + i + 1, tipY + half, color)
			ArrowDirection.LEFT -> guiGraphics.fill(tipX + size - i - 1, tipY - half, tipX + size - i, tipY + half, color)
			ArrowDirection.DOWN -> guiGraphics.fill(tipX - half, tipY - size + i, tipX + half, tipY - size + i + 1, color)
			ArrowDirection.UP -> guiGraphics.fill(tipX - half, tipY + size - i - 1, tipX + half, tipY + size - i, color)
		}
	}
}

/**
 * Draws a short wavy line, for [ConnectorStyle.DISCONNECTED] and for parents that aren't in the forest.
 *
 * @param angleSign bends it to one side, to keep several from the same point apart
 */
private fun drawWavyStub(
	guiGraphics: GuiGraphics,
	startX: Float,
	startY: Float,
	dirX: Float,
	dirY: Float,
	length: Int,
	thickness: Int,
	color: Int,
	animPhase: Float,
	angleSign: Int = 0,
) {
	val dirLen = sqrt(dirX * dirX + dirY * dirY)
	if (dirLen < 0.0001f || length <= 0) return
	val ux = dirX / dirLen
	val uy = dirY / dirLen
	val nx = -uy
	val ny = ux
	val dimColor = dimAlpha(color, 0.5f)
	val t = thickness.toFloat()
	var pos = 0
	while (pos < length) {
		val segEnd = minOf(pos + WAVE_SEGMENT_LENGTH, length)
		val phase = pos.toDouble() / WAVE_SEGMENT_LENGTH
		val wave = (sin(phase * 0.9 - animPhase * 2 * Math.PI) * WAVE_AMPLITUDE).toFloat()
		val ramp = angleSign * STUB_ANGLE_OFFSET * pos / length.toFloat()
		val perp = wave + ramp
		val x1 = startX + ux * pos + nx * perp
		val y1 = startY + uy * pos + ny * perp
		val x2 = startX + ux * segEnd + nx * perp
		val y2 = startY + uy * segEnd + ny * perp
		fillLine(guiGraphics, x1, y1, x2, y2, t, dimColor)
		pos = segEnd
	}
}

/**
 * Draws a connector with square corners.
 *
 * @param points the path, from child to parent. The arrowhead goes on the last part.
 */
private fun drawPolyline(guiGraphics: GuiGraphics, points: List<IntArray>, thickness: Int, color: Int, style: ConnectorStyle, animation: ConnectorAnimation, animPhase: Float) {
	val segmentCount = points.size - 1
	for (i in 0 until segmentCount) {
		val (x1, y1) = points[i]
		val (x2, y2) = points[i + 1]
		val isLast = i == segmentCount - 1
		if (isLast && style == ConnectorStyle.ARROW) {
			val direction = directionOf(x1, y1, x2, y2)
			val (trimmedX, trimmedY) = pullBack(x2, y2, direction, ARROWHEAD_SIZE)
			drawSegment(guiGraphics, x1, y1, trimmedX, trimmedY, thickness, color, style, animation, animPhase)
			drawArrowhead(guiGraphics, x2, y2, ARROWHEAD_SIZE, color, direction)
		} else {
			drawSegment(guiGraphics, x1, y1, x2, y2, thickness, color, style, animation, animPhase)
		}
	}
}

private operator fun IntArray.component1() = this[0]
private operator fun IntArray.component2() = this[1]
private operator fun FloatArray.component1() = this[0]
private operator fun FloatArray.component2() = this[1]

/**
 * A connector as drawn in a frame. It goes from output [childSlot] of [child] to input [parentSlot] of
 * [parent], either of them `-1` if there's no port. [points] are on the screen.
 */
private class DrawnConnector(
	val child: Int,
	val parent: Int,
	val parentSlot: Int,
	val childSlot: Int,
	val points: List<IntArray>,
	val thickness: Int,
	val color: Int,
	val style: ConnectorStyle,
	val animation: ConnectorAnimation,
	val animPhase: Float,
	val spline: Boolean,
) {
	/** The shortest distance from screen point ([px], [py]) to this connector's route. */
	fun distanceTo(px: Float, py: Float): Float {
		var best = Float.MAX_VALUE
		for (k in 0 until points.size - 1) {
			val ax = points[k][0].toFloat()
			val ay = points[k][1].toFloat()
			val dx = points[k + 1][0] - ax
			val dy = points[k + 1][1] - ay
			val lengthSquared = dx * dx + dy * dy
			val t = if (lengthSquared == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0f, 1f)
			val ex = ax + t * dx - px
			val ey = ay + t * dy - py
			best = minOf(best, sqrt(ex * ex + ey * ey))
		}
		return best
	}
}

/** [color] with its alpha cut to [DIMMED_ALPHA_FRACTION], for connectors behind a highlighted one. */
private fun dimmed(color: Int): Int {
	val alpha = ((color ushr 24) * DIMMED_ALPHA_FRACTION).toInt()
	return (alpha shl 24) or (color and 0x00FFFFFF)
}

/**
 * Draws a line at any angle, for [ConnectorShape.SPLINE]. The result is the same whichever end comes first, and
 * isn't rounded to whole pixels, so that segments meet.
 */
private fun fillLine(guiGraphics: GuiGraphics, x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float, color: Int) {
	var originX = x1
	var originY = y1
	var dx = x2 - x1
	var dy = y2 - y1
	val length = sqrt(dx * dx + dy * dy)
	if (length < 0.0001f) return

	if (dx < 0f || (dx == 0f && dy < 0f)) {
		originX = x2
		originY = y2
		dx = -dx
		dy = -dy
	}

	val angle = atan2(dy, dx)
	guiGraphics {
		pose {
			translate(originX.toDouble(), originY.toDouble(), 0.0)
			mulPose(Quaternionf(AxisAngle4f(angle, 0f, 0f, 1f)))
			// Not rounded to whole pixels: segments of a curve would no longer meet at the corners, and thin lines
			// would shift to one side.
			scale(length, thickness, 1f)
			translate(0.0, -0.5, 0.0)
			fill(0, 0, 1, 1, color)
		}
	}
}

/** Draws a triangle pointing in any direction, as the arrowhead of [ConnectorShape.SPLINE]. */
private fun fillTriangle(guiGraphics: GuiGraphics, tipX: Float, tipY: Float, dirX: Float, dirY: Float, size: Float, color: Int) {
	val length = sqrt(dirX * dirX + dirY * dirY)
	if (length < 0.0001f) return
	val s = maxOf(1, size.roundToInt())
	val angle = atan2(dirY, dirX)
	guiGraphics {
		pose {
			translate(tipX.toDouble(), tipY.toDouble(), 0.0)
			mulPose(Quaternionf(AxisAngle4f(angle, 0f, 0f, 1f)))
			drawArrowhead(guiGraphics, 0, 0, s, color, ArrowDirection.RIGHT)
		}
	}
}

/**
 * Replaces each corner of a path with an arc.
 *
 * @param cornerRadius the radius, less where a side is too short for it
 */
private fun roundOrthogonalPolyline(rawPoints: List<IntArray>, cornerRadius: Float): List<FloatArray> {
	val points = rawPoints.filterIndexed { i, p -> i == 0 || p[0] != rawPoints[i - 1][0] || p[1] != rawPoints[i - 1][1] }
	if (points.size < 2) return points.map { floatArrayOf(it[0].toFloat(), it[1].toFloat()) }
	if (points.size == 2) {
		return listOf(
			floatArrayOf(points[0][0].toFloat(), points[0][1].toFloat()),
			floatArrayOf(points[1][0].toFloat(), points[1][1].toFloat()),
		)
	}

	val result = mutableListOf<FloatArray>()
	result += floatArrayOf(points[0][0].toFloat(), points[0][1].toFloat())

	for (i in 1 until points.size - 1) {
		val x0 = points[i - 1][0].toFloat(); val y0 = points[i - 1][1].toFloat()
		val x1 = points[i][0].toFloat(); val y1 = points[i][1].toFloat()
		val x2 = points[i + 1][0].toFloat(); val y2 = points[i + 1][1].toFloat()
		val dxIn = x1 - x0
		val dyIn = y1 - y0
		val dxOut = x2 - x1
		val dyOut = y2 - y1
		val lenIn = hypot(dxIn.toDouble(), dyIn.toDouble()).toFloat()
		val lenOut = hypot(dxOut.toDouble(), dyOut.toDouble()).toFloat()
		if (lenIn < 0.0001f || lenOut < 0.0001f) {
			result += floatArrayOf(x1, y1)
			continue
		}
		val r = minOf(cornerRadius, lenIn / 2f, lenOut / 2f)
		if (r < 1f) {
			result += floatArrayOf(x1, y1)
			continue
		}
		val uxIn = dxIn / lenIn
		val uyIn = dyIn / lenIn
		val uxOut = dxOut / lenOut
		val uyOut = dyOut / lenOut

		val cross = uxIn * uyOut - uyIn * uxOut
		if (abs(cross) < 0.0001f) {
			result += floatArrayOf(x1, y1)
			continue
		}

		val ax = x1 - uxIn * r
		val ay = y1 - uyIn * r
		val bx = x1 + uxOut * r
		val by = y1 + uyOut * r

		val px: Float
		val py: Float
		if (cross > 0f) {
			px = -uyIn
			py = uxIn
		} else {
			px = uyIn
			py = -uxIn
		}
		val cx = ax + px * r
		val cy = ay + py * r

		val startAngle = atan2(ay - cy, ax - cx)
		val endAngle = atan2(by - cy, bx - cx)
		var delta = endAngle - startAngle
		while (delta > Math.PI) delta -= (2.0 * Math.PI).toFloat()
		while (delta < -Math.PI) delta += (2.0 * Math.PI).toFloat()
		if (cross > 0f && delta < 0f) delta += (2.0 * Math.PI).toFloat()
		if (cross < 0f && delta > 0f) delta -= (2.0 * Math.PI).toFloat()

		result += floatArrayOf(ax, ay)
		for (s in 1 until SPLINE_CORNER_SAMPLES) {
			val t = s.toFloat() / SPLINE_CORNER_SAMPLES
			val a = startAngle + delta * t
			result += floatArrayOf(cx + cos(a) * r, cy + sin(a) * r)
		}
		result += floatArrayOf(bx, by)
	}

	val last = points.last()
	result += floatArrayOf(last[0].toFloat(), last[1].toFloat())
	return result
}

/** The distance along the path to each of [points]. */
private fun cumulativeLengths(points: List<FloatArray>): FloatArray {
	val lengths = FloatArray(points.size)
	for (i in 1 until points.size) {
		val (x1, y1) = points[i - 1]
		val (x2, y2) = points[i]
		lengths[i] = lengths[i - 1] + hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat()
	}
	return lengths
}

/** Cuts a path off at [maxLength], to make room for the arrowhead. */
private fun clipToLength(dense: List<FloatArray>, lengths: FloatArray, maxLength: Float): Pair<List<FloatArray>, FloatArray> {
	if (maxLength >= lengths.last()) return dense to lengths
	var i = 0
	while (i < lengths.size - 2 && lengths[i + 1] < maxLength) i++
	val segStart = lengths[i]
	val segEnd = lengths[i + 1]
	val segLen = segEnd - segStart
	val segT = if (segLen < 0.0001f) 0f else ((maxLength - segStart) / segLen).coerceIn(0f, 1f)
	val (x0, y0) = dense[i]
	val (x1, y1) = dense[i + 1]
	val cutPoint = floatArrayOf(x0 + (x1 - x0) * segT, y0 + (y1 - y0) * segT)
	return (dense.subList(0, i + 1) + listOf(cutPoint)) to (lengths.copyOfRange(0, i + 1) + floatArrayOf(maxLength))
}

/** Fills the gap between two segments that meet at an angle. */
private fun fillJointDot(guiGraphics: GuiGraphics, x: Float, y: Float, thickness: Float, color: Int) {
	guiGraphics {
		pose {
			// Not rounded, since being half a pixel off would show.
			translate(x.toDouble(), y.toDouble(), 0.0)
			scale(thickness, thickness, 1f)
			translate(-0.5, -0.5, 0.0)
			fill(0, 0, 1, 1, color)
		}
	}
}

/** Draws the part of a path between two distances along it. */
private fun drawRange(guiGraphics: GuiGraphics, dense: List<FloatArray>, lengths: FloatArray, rangeStart: Float, rangeEnd: Float, thickness: Float, color: Int) {
	if (rangeEnd <= rangeStart) return
	for (i in 0 until dense.size - 1) {
		val segStart = lengths[i]
		val segEnd = lengths[i + 1]
		if (segEnd <= rangeStart) continue
		if (segStart >= rangeEnd) break
		val segLen = segEnd - segStart
		val clipStart = maxOf(segStart, rangeStart)
		val clipEnd = minOf(segEnd, rangeEnd)
		val tStart = if (segLen < 0.0001f) 0f else (clipStart - segStart) / segLen
		val tEnd = if (segLen < 0.0001f) 1f else (clipEnd - segStart) / segLen
		val (x0, y0) = dense[i]
		val (x1, y1) = dense[i + 1]
		val ax = x0 + (x1 - x0) * tStart
		val ay = y0 + (y1 - y0) * tStart
		val bx = x0 + (x1 - x0) * tEnd
		val by = y0 + (y1 - y0) * tEnd
		fillLine(guiGraphics, ax, ay, bx, by, thickness, color)
		if (i > 0 && segStart > rangeStart && segStart < rangeEnd) fillJointDot(guiGraphics, x0, y0, thickness, color)
	}
}

/** Draws a connector with rounded corners. Like [drawPolyline] otherwise. */
private fun drawSplinePolyline(guiGraphics: GuiGraphics, points: List<IntArray>, thickness: Int, color: Int, style: ConnectorStyle, animation: ConnectorAnimation, animPhase: Float, cornerRadius: Float) {
	val fullDense = roundOrthogonalPolyline(points, cornerRadius)
	val fullLengths = cumulativeLengths(fullDense)
	val t = thickness.toFloat()

	val dashLength = when (style) {
		ConnectorStyle.DOTTED -> DOT_LENGTH.toFloat()
		ConnectorStyle.DASHED -> DASH_LENGTH.toFloat()
		else -> null
	}
	val bodyLength = if (style == ConnectorStyle.ARROW) (fullLengths.last() - ARROWHEAD_SIZE).coerceAtLeast(0f) else fullLengths.last()
	val (dense, lengths) = clipToLength(fullDense, fullLengths, bodyLength)
	val total = lengths.last()

	if (animation == ConnectorAnimation.FLOWING) {
		val dimColor = dimAlpha(color, 0.35f)
		for (i in 0 until dense.size - 1) {
			val (x1, y1) = dense[i]
			val (x2, y2) = dense[i + 1]
			fillLine(guiGraphics, x1, y1, x2, y2, t, dimColor)
			if (i > 0) fillJointDot(guiGraphics, x1, y1, t, dimColor)
		}
		val shift = animPhase * FLOW_PATTERN_PERIOD
		var dashStart = shift.mod(FLOW_PATTERN_PERIOD.toFloat()) - FLOW_PATTERN_PERIOD
		while (dashStart < total) {
			drawRange(guiGraphics, dense, lengths, dashStart.coerceAtLeast(0f), (dashStart + FLOW_DASH_LENGTH).coerceAtMost(total), t, color)
			dashStart += FLOW_PATTERN_PERIOD
		}
	} else if (dashLength != null) {
		var dashStart = 0f
		var on = true
		while (dashStart < total) {
			val dashEnd = (dashStart + dashLength).coerceAtMost(total)
			if (on) drawRange(guiGraphics, dense, lengths, dashStart, dashEnd, t, color)
			dashStart = dashEnd
			on = !on
		}
	} else {
		drawRange(guiGraphics, dense, lengths, 0f, total, t, color)
	}

	if (style == ConnectorStyle.ARROW) {
		val (tipX, tipY) = fullDense.last()
		val (prevX, prevY) = dense.last()
		fillTriangle(guiGraphics, tipX, tipY, tipX - prevX, tipY - prevY, ARROWHEAD_SIZE.toFloat(), color)
	}
}

/**
 * The path between two nodes, from child to parent: three straight lines, or a way round below the columns in
 * between.
 *
 * @param detour whether to go round. Only do so if something is in the way, or every long connector would run
 *   below the graph.
 * @param detourClearanceY the height to go round at
 */
private fun pointsFor(
	childEdgeX: Int,
	childCenterY: Int,
	parentEdgeX: Int,
	parentCenterY: Int,
	halfGap: Int,
	detour: Boolean,
	detourClearanceY: Int,
	detourMargin: Int,
): List<IntArray> {
	val towardParent = if (parentEdgeX >= childEdgeX) 1 else -1

	if (!detour) {
		val midX = parentEdgeX - towardParent * halfGap
		return listOf(
			intArrayOf(childEdgeX, childCenterY),
			intArrayOf(midX, childCenterY),
			intArrayOf(midX, parentCenterY),
			intArrayOf(parentEdgeX, parentCenterY),
		)
	}

	val detourDownX = childEdgeX + towardParent * halfGap
	val detourUpX = parentEdgeX - towardParent * halfGap
	val detourY = detourClearanceY + detourMargin
	return listOf(
		intArrayOf(childEdgeX, childCenterY),
		intArrayOf(detourDownX, childCenterY),
		intArrayOf(detourDownX, detourY),
		intArrayOf(detourUpX, detourY),
		intArrayOf(detourUpX, parentCenterY),
		intArrayOf(parentEdgeX, parentCenterY),
	)
}

/** The colour to tint a node with for [animation]. Changes every frame. */
private fun tintFor(animation: NodeAnimation): Int = when (animation) {
	NodeAnimation.NONE -> -1
	NodeAnimation.DISABLED -> {
		val gray = (DISABLED_GRAY * 255).roundToInt().coerceIn(0, 255)
		(0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
	}
	NodeAnimation.BLINKING -> {
		val phase = ((System.currentTimeMillis() % BLINK_PERIOD_MS).toFloat() / BLINK_PERIOD_MS)
		val pulse = (sin(phase * 2 * Math.PI) * 0.5 + 0.5).toFloat()
		val alpha = BLINK_MIN_ALPHA + (1f - BLINK_MIN_ALPHA) * pulse
		((alpha * 255).roundToInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
	}
}

/**
 * Draws a node at the canvas's zoom.
 *
 * @param animation the effect to draw it with
 * @param visible whether it's drawn. It takes up space either way.
 */
@Composable
private fun ZoomedBox(zoom: Float, animation: NodeAnimation, visible: Boolean, content: @Composable () -> Unit) {
	val measurePolicy = remember(zoom) {
		MeasurePolicy { _, measurables, constraints ->
			val placeable = measurables.firstOrNull()?.measure(
				Constraints(
					minWidth = ceil(constraints.minWidth / zoom).toInt(),
					maxWidth = Int.MAX_VALUE,
					minHeight = ceil(constraints.minHeight / zoom).toInt(),
					maxHeight = Int.MAX_VALUE,
				),
			)
			val width = maxOf(((placeable?.width ?: 0) * zoom).roundToInt(), constraints.minWidth)
			val height = maxOf(((placeable?.height ?: 0) * zoom).roundToInt(), constraints.minHeight)
			MeasureResult(width, height) {
				placeable?.placeAt(0, 0)
			}
		}
	}
	Layout(
		name = "ZoomedBox",
		measurePolicy = measurePolicy,
		renderer = object : Renderer {
			override fun render(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
				if (zoom != 1f) {
					guiGraphics.pose().pushPose()
					guiGraphics.pose().translate(x.toDouble(), y.toDouble(), 0.0)
					guiGraphics.pose().scale(zoom, zoom, 1f)
					guiGraphics.pose().translate(-x.toDouble(), -y.toDouble(), 0.0)
				}
			}

			override fun renderAfterChildren(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
				if (zoom != 1f) {
					guiGraphics.pose().popPose()
				}
			}
		},
		content = { Tinted(tint = { if (visible) tintFor(animation) else 0 }) { content() } },
	)
}

/**
 * A canvas with nodes and connectors between them, for skill trees and node graphs. It can be moved and zoomed.
 * Each level of the tree is a column, and connectors go round nodes that are in the way.
 *
 * By default a node with several parents is drawn under each of them. Set [dedupe] to draw it once, connected to
 * all of them.
 *
 * Functions that take a node are given the child's end of a connector.
 *
 * @param roots the nodes to start from
 * @param children a node's children
 * @param content draws a node
 * @param parents a node's additional parents. A parent that isn't in the tree is shown as a short stub.
 * @param key tells whether two nodes are the same, for [dedupe]
 * @param connectorStyle the line style of a node's connector. Connectors to hidden nodes are always
 *   [ConnectorStyle.DISCONNECTED].
 * @param connectorColor the colour of a node's connector
 * @param connectorThickness the thickness of a node's connector
 * @param connectorAnimation the animation of a node's connector
 * @param connectorAnimationAt the animation of one connector, instead of [connectorAnimation]. Given the node it
 *   leaves, the one it enters and the input it enters by, or `-1`. For nodes with several outputs.
 * @param connectorColorAt the colour of one connector, instead of [connectorColor]. Works like
 *   [connectorAnimationAt].
 * @param connectorShape the path of a node's connector
 * @param connectorDirection which end of a node's connector the arrow and the flow point to
 * @param nodeAnimation an effect on the node itself
 * @param nodeHalo the colour of a glow around a node, as ARGB. Asked every frame, so it can fade.
 * @param rootAlignment the side the roots are on
 * @param visible whether a node is shown. Hidden nodes still take up space.
 * @param onVisibilityChanged called when a node scrolls into or out of view
 * @param state the position and zoom, for controlling it yourself
 * @param backgroundLayers see [PannableCanvas]
 * @param panelTexture see [PannableCanvas]
 * @param panelVariant see [PannableCanvas]
 * @param panelContentPadding see [PannableCanvas]
 * @param editing makes the graph editable
 * @param gestures input handlers for the canvas. Unlike handlers on a parent, they also work in full screen.
 */
@Composable
fun <T> NodeTreeView(
	roots: List<T>,
	children: (T) -> List<T>,
	parents: ((T) -> List<T>)? = null,
	modifier: Modifier = Modifier,
	columnGap: Int = DEFAULT_COLUMN_GAP,
	rowGap: Int = DEFAULT_ROW_GAP,
	connectorStyle: (T) -> ConnectorStyle = { ConnectorStyle.SOLID },
	connectorColor: (T) -> Int = { DEFAULT_LINE_COLOR },
	connectorThickness: (T) -> Int = { DEFAULT_LINE_THICKNESS },
	connectorAnimation: (T) -> ConnectorAnimation = { ConnectorAnimation.NONE },
	connectorAnimationAt: ((child: T, parent: T, parentSlot: Int) -> ConnectorAnimation)? = null,
	connectorColorAt: ((child: T, parent: T, parentSlot: Int) -> Int)? = null,
	connectorShape: (T) -> ConnectorShape = { ConnectorShape.ELBOW },
	connectorDirection: (T) -> ConnectorDirection = { ConnectorDirection.CHILD_TO_PARENT },
	nodeAnimation: (T) -> NodeAnimation = { NodeAnimation.NONE },
	nodeHalo: ((T) -> Int)? = null,
	rootAlignment: RootAlignment = RootAlignment.START,
	dedupe: Boolean = false,
	showNodeHints: Boolean = true,
	key: (T) -> Any? = { it },
	visible: (T) -> Boolean = { true },
	onVisibilityChanged: (T, Boolean) -> Unit = { _, _ -> },
	state: PannableCanvasState = rememberPannableCanvasState(),
	backgroundLayers: List<CanvasLayer> = emptyList(),
	panelTexture: String = "surface",
	panelVariant: String? = "inset_transparent",
	panelContentPadding: Int = 2,
	editing: NodeGraphEditing<T>? = null,
	gestures: Modifier = Modifier,
	content: @Composable (T) -> Unit,
) {
	val flat = remember(roots, dedupe) { layoutForest(roots, children, parents, dedupe, key) }
	val ownedChildren = remember(flat) {
		val owned = List(flat.size) { mutableListOf<Int>() }
		for (i in flat.indices) flat[i].parents.firstOrNull()?.let { owned[it] += i }
		owned
	}
	val rows = remember(flat) { assignRows(flat, ownedChildren) }
	val zoom = state.zoom

	val positioned = remember { mutableListOf<IntArray>() }
	val previousVisibility = remember { mutableListOf<Boolean?>() }

	// Read every recomposition rather than remembered: a position changes as the player drags, and
	// the layout below has to be rebuilt when it does.
	val placements = editing?.let { editor -> flat.map { editor.positionOf(it.node) } }

	// The space each node's port labels need, in screen pixels. A list of pairs, so that it compares equal
	// when nothing has changed and the layout isn't redone.
	val portRoom = editing
		?.takeIf { it.ports }
		?.let { editor -> flat.map { portRoomFor(editor, it.node, zoom) } }
		?: flat.map { 0 to 0 }

	val measurePolicy = remember(flat, rows, columnGap, rowGap, zoom, rootAlignment, placements, portRoom) {
		MeasurePolicy { _, measurables, _ ->
			val loose = Constraints(minWidth = 0, maxWidth = Int.MAX_VALUE, minHeight = 0, maxHeight = Int.MAX_VALUE)
			// Measured twice: how much space the labels need depends on how wide the content is.
			val natural = measurables.map { it.measure(loose) }
			val sizes = measurables.mapIndexed { i, measurable ->
				val (extraWidth, neededHeight) = portRoom.getOrElse(i) { 0 to 0 }
				measurable.measure(
					Constraints(
						minWidth = natural[i].width + extraWidth,
						maxWidth = Int.MAX_VALUE,
						minHeight = maxOf(natural[i].height, neededHeight),
						maxHeight = Int.MAX_VALUE,
					),
				)
			}
			val scaledColumnGap = (columnGap * zoom).roundToInt()
			val scaledRowGap = (rowGap * zoom).roundToInt()

			val maxDepth = flat.maxOfOrNull { it.depth } ?: 0
			val columnWidth = IntArray(maxDepth + 1)
			for (i in flat.indices) columnWidth[flat[i].depth] = maxOf(columnWidth[flat[i].depth], sizes[i].width)
			val columnX = IntArray(maxDepth + 1)
			for (d in 1..maxDepth) columnX[d] = columnX[d - 1] + columnWidth[d - 1] + scaledColumnGap
			val totalContentWidth = if (maxDepth >= 0) columnX[maxDepth] + columnWidth[maxDepth] else 0
			fun columnXFor(depth: Int): Int =
				if (rootAlignment == RootAlignment.END) totalContentWidth - columnX[depth] - columnWidth[depth] else columnX[depth]

			val leafRowCount = (rows.maxOrNull()?.let { floor(it).toInt() } ?: 0) + 1
			val rowHeight = IntArray(leafRowCount) { FALLBACK_ROW_HEIGHT }
			for (i in flat.indices) {
				val row = rows[i]
				if (row == floor(row)) {
					val slot = row.toInt().coerceIn(0, leafRowCount - 1)
					rowHeight[slot] = maxOf(rowHeight[slot], sizes[i].height)
				}
			}
			val rowY = IntArray(leafRowCount + 1)
			for (r in 1..leafRowCount) rowY[r] = rowY[r - 1] + rowHeight[r - 1] + scaledRowGap

			fun rowCenterY(row: Float): Int {
				val lower = floor(row).toInt().coerceIn(0, leafRowCount - 1)
				val upper = ceil(row).toInt().coerceIn(0, leafRowCount - 1)
				val lowerCenter = rowY[lower] + rowHeight[lower] / 2f
				if (lower == upper) return lowerCenter.roundToInt()
				val upperCenter = rowY[upper] + rowHeight[upper] / 2f
				return (lowerCenter + (upperCenter - lowerCenter) * (row - lower)).roundToInt()
			}

			positioned.clear()
			for (i in flat.indices) {
				// Nodes with a position go there, the rest into columns and rows, see NodeGraphEditing.positionOf.
				val placed = placements?.get(i)
				val x = if (placed != null) (placed.x * zoom).roundToInt() else columnXFor(flat[i].depth)
				val y = if (placed != null) (placed.y * zoom).roundToInt() else rowCenterY(rows[i]) - sizes[i].height / 2
				positioned += intArrayOf(x, y, sizes[i].width, sizes[i].height)
			}

			val autoHeight = if (leafRowCount > 0) rowY[leafRowCount] - scaledRowGap else 0
			val canvasWidth = flat.indices.maxOfOrNull { positioned[it][0] + sizes[it].width } ?: 0
			val canvasHeight = maxOf(autoHeight, flat.indices.maxOfOrNull { positioned[it][1] + sizes[it].height } ?: 0)

			MeasureResult(canvasWidth, canvasHeight) {
				for (i in flat.indices) sizes[i].placeAt(positioned[i][0], positioned[i][1])
			}
		}
	}

	// Where the canvas sits on screen, so a pointer position can be read in content space.
	val canvasOrigin = remember { intArrayOf(0, 0) }
	// What the pointer is currently doing: nothing, moving a node, or pulling a connection out of a
	// port. One slot rather than three flags, because they are mutually exclusive by construction.
	var gesture by remember { mutableStateOf(GraphGesture.NONE) }
	var gestureIndex by remember { mutableStateOf(-1) }
	var gestureFromInput by remember { mutableStateOf(false) }
	var gestureSlot by remember { mutableStateOf(0) }
	// If the drag started at a connected input, the node that was connected to it and by which port.
	var gestureCarried by remember { mutableStateOf(-1) }
	var gestureCarriedSlot by remember { mutableStateOf(0) }
	var gestureMoved by remember { mutableStateOf(false) }
	var loosePointX by remember { mutableStateOf(0) }
	var loosePointY by remember { mutableStateOf(0) }
	// Where the selection box was started, on the canvas. See [GraphGesture.BOX].
	var boxStartX by remember { mutableStateOf(0) }
	var boxStartY by remember { mutableStateOf(0) }

	/** The index of the node under a content-space point, topmost first, or `-1`. */
	fun nodeAt(cx: Int, cy: Int): Int {
		if (positioned.size != flat.size) return -1
		for (i in flat.indices.reversed()) {
			val p = positioned[i]
			if (cx >= p[0] && cx < p[0] + p[2] && cy >= p[1] && cy < p[1] + p[3]) return i
		}
		return -1
	}

	/** How many inputs a node has. */
	fun inputPorts(i: Int): Int = editing?.inputCount?.invoke(flat[i].node)?.coerceAtLeast(0) ?: 0

	/** How many outputs a node has. */
	fun outputPorts(i: Int): Int = editing?.outputCount?.invoke(flat[i].node)?.coerceAtLeast(0) ?: 0

	/** What is written beside node [i]'s nodule [slot], or `null` where nothing is. */
	fun portLabel(i: Int, input: Boolean, slot: Int): Component? =
		editing?.portLabel?.invoke(flat[i].node, input, slot)

	/**
	 * Where a port is on the canvas. The ports of a side are spread evenly along it, and the inputs are on the side
	 * where the node's children are.
	 */
	fun portCenter(i: Int, input: Boolean, slot: Int = 0): IntArray {
		val p = positioned[i]
		val childrenOnLeft = rootAlignment == RootAlignment.END
		val onLeft = if (input) childrenOnLeft else !childrenOnLeft
		val x = if (onLeft) p[0] else p[0] + p[2]
		val count = (if (input) inputPorts(i) else outputPorts(i)).coerceAtLeast(1)
		// Given in the node's own pixels, so scale it. See [NodeGraphEditing.portInset].
		val inset = (((editing?.portInset?.invoke(flat[i].node) ?: 0) * zoom).roundToInt()).coerceIn(0, p[3])

		// The inset is there to keep labels off the title. Ports without one can go next to it.
		val overhead = if (inset <= 0) emptyList() else (0 until count).filter { portLabel(i, input, it) == null }
		val below = (0 until count).filter { it !in overhead }
		if (slot in overhead) {
			val at = overhead.indexOf(slot)
			return intArrayOf(x, p[1] + inset * (at + 1) / (overhead.size + 1))
		}
		val at = below.indexOf(slot).coerceAtLeast(0)
		val span = p[3] - inset
		return intArrayOf(x, p[1] + inset + span * (at + 1) / (below.size + 1))
	}

	/**
	 * Every input of [consumerIndex] that [producerIndex] is connected to. Can be more than one, e.g. when a value
	 * is added to itself. Empty if [NodeGraphEditing.producerAt] doesn't say.
	 *
	 * The list of children can't be used for this: it has no gaps for inputs that aren't connected.
	 */
	fun slotsOf(consumerIndex: Int, producerIndex: Int): List<Int> {
		val editor = editing ?: return emptyList()
		val consumer = flat[consumerIndex].node
		val producerKey = key(flat[producerIndex].node)
		return (0 until inputPorts(consumerIndex)).filter { slot ->
			editor.producerAt(consumer, slot)?.let { key(it) } == producerKey
		}
	}

	/** The nodule under a content-space point as `node index, isInput, slot`, or `null`. */
	fun portAt(cx: Int, cy: Int): Triple<Int, Boolean, Int>? {
		if (positioned.size != flat.size) return null
		val reach = maxOf(PORT_RADIUS + 2, ((PORT_RADIUS + 2) * zoom).roundToInt())
		for (i in flat.indices.reversed()) {
			for (slot in 0 until inputPorts(i)) {
				val c = portCenter(i, true, slot)
				if (abs(cx - c[0]) <= reach && abs(cy - c[1]) <= reach) return Triple(i, true, slot)
			}
			for (slot in 0 until outputPorts(i)) {
				val c = portCenter(i, false, slot)
				if (abs(cx - c[0]) <= reach && abs(cy - c[1]) <= reach) return Triple(i, false, slot)
			}
		}
		return null
	}

	/**
	 * The point on the canvas under the mouse, or `null` during a drag or outside the view.
	 *
	 * @param x the left edge of the canvas on the screen
	 * @param y the top edge of the canvas on the screen
	 */
	fun hoverPoint(x: Int, y: Int, mouseX: Int, mouseY: Int): Pair<Int, Int>? {
		if (gesture != GraphGesture.NONE) return null
		if (mouseX < state.originX || mouseX >= state.originX + state.viewportWidth) return null
		if (mouseY < state.originY || mouseY >= state.originY + state.viewportHeight) return null
		return (mouseX - x) to (mouseY - y)
	}

	/**
	 * The connectors to highlight, as indices into [drawn]: all those at the port under the mouse, or else the one
	 * closest to it, if it's close enough.
	 *
	 * @param x the left edge of the canvas on the screen
	 * @param y the top edge of the canvas on the screen
	 */
	fun highlightedConnectors(drawn: List<DrawnConnector>, hover: Pair<Int, Int>?, x: Int, y: Int): Set<Int> {
		val (cx, cy) = hover ?: return emptySet()
		portAt(cx, cy)?.let { (index, input, slot) ->
			return drawn.indices.filterTo(hashSetOf()) { c ->
				val connector = drawn[c]
				if (input) connector.parent == index && connector.parentSlot == slot
				else connector.child == index && (connector.childSlot == slot || connector.childSlot < 0)
			}
		}
		if (nodeAt(cx, cy) >= 0) return emptySet()
		val screenX = cx + x
		val screenY = cy + y
		var best = -1
		var bestDistance = Float.MAX_VALUE
		for ((c, connector) in drawn.withIndex()) {
			val reach = connector.thickness / 2f + maxOf(2f, HOVER_REACH * zoom)
			val distance = connector.distanceTo(screenX.toFloat(), screenY.toFloat())
			if (distance <= reach && distance < bestDistance) {
				best = c
				bestDistance = distance
			}
		}
		return if (best < 0) emptySet() else setOf(best)
	}

	// On the canvas rather than on the drawn graph, which is only as big as the graph: a box has to
	// start from empty canvas beyond the last node as readily as from between two of them.
	val editorGestures = if (editing == null) Modifier else Modifier
		.onPointerEvent<UINode>(PointerEventType.PRESS) { _, event ->
			val cx = event.mouseX.toInt() - canvasOrigin[0]
			val cy = event.mouseY.toInt() - canvasOrigin[1]
			// With box selection on, the middle button is the pan, anywhere on the canvas.
			if (editing.onBoxSelect != null && event.button == MouseButton.MIDDLE) {
				gesture = GraphGesture.NONE
				return@onPointerEvent
			}
			gestureMoved = false
			loosePointX = cx
			loosePointY = cy
			val port = if (editing.ports) portAt(cx, cy) else null
			val hit = nodeAt(cx, cy)
			when {
				port != null -> {
					gesture = GraphGesture.CONNECT
					gestureIndex = port.first
					gestureFromInput = port.second
					gestureSlot = port.third
					// Dragging a connected input picks up its connection, by the end at this node.
					val held = if (!port.second) null else editing.producerAt(flat[port.first].node, port.third)
					gestureCarried = held?.let { carried -> flat.indexOfFirst { key(it.node) == key(carried) } } ?: -1
					gestureCarriedSlot =
						if (held == null) 0 else editing.producerOutput(flat[port.first].node, port.third)
					event.consume()
				}
				hit >= 0 -> {
					gesture = GraphGesture.MOVE
					gestureIndex = hit
					event.consume()
				}
				editing.onBoxSelect != null && event.button == MouseButton.LEFT -> {
					gesture = GraphGesture.BOX
					gestureIndex = -1
					boxStartX = cx
					boxStartY = cy
					event.consume()
				}
				// Left for the canvas beneath: an unclaimed press is a pan, or a background
				// click if it turns out not to travel.
				else -> gesture = GraphGesture.NONE
			}
		}
		.onDrag<UINode> { _, event ->
			if (gesture == GraphGesture.BOX) {
				loosePointX = event.mouseX.toInt() - canvasOrigin[0]
				loosePointY = event.mouseY.toInt() - canvasOrigin[1]
				event.consume()
				return@onDrag
			}
			if (gesture == GraphGesture.NONE || gestureIndex !in flat.indices) return@onDrag
			gestureMoved = true
			loosePointX = event.mouseX.toInt() - canvasOrigin[0]
			loosePointY = event.mouseY.toInt() - canvasOrigin[1]
			if (gesture == GraphGesture.MOVE && positioned.size == flat.size) {
				// The selection moves together. Divided by the zoom, as positions are in content pixels.
				val moving = if (editing.isSelected(flat[gestureIndex].node))
					flat.indices.filter { editing.isSelected(flat[it].node) }
				else listOf(gestureIndex)
				for (i in moving) {
					val p = positioned[i]
					val x = ((p[0] + event.dragX).toFloat() / zoom).roundToInt()
					val y = ((p[1] + event.dragY).toFloat() / zoom).roundToInt()
					editing.onNodeMoved(flat[i].node, x, y)
				}
			}
			// Either way this drag belongs to the graph, not to the pan underneath it.
			event.consume()
		}
		.onPointerEvent<UINode>(PointerEventType.GLOBAL_RELEASE) { _, event ->
			if (gesture == GraphGesture.BOX) {
				gesture = GraphGesture.NONE
				val endX = event.mouseX.toInt() - canvasOrigin[0]
				val endY = event.mouseY.toInt() - canvasOrigin[1]
				val left = minOf(boxStartX, endX)
				val right = maxOf(boxStartX, endX)
				val top = minOf(boxStartY, endY)
				val bottom = maxOf(boxStartY, endY)
				val clicked = right - left <= BOX_CLICK_SLOP && bottom - top <= BOX_CLICK_SLOP
				val touched = if (clicked || positioned.size != flat.size) emptyMap() else flat.indices
					.filter { i ->
						val p = positioned[i]
						visible(flat[i].node) && p[0] < right && p[0] + p[2] > left && p[1] < bottom && p[1] + p[3] > top
					}
					.associate { i ->
						flat[i].node to NodeOffset((positioned[i][0] / zoom).roundToInt(), (positioned[i][1] / zoom).roundToInt())
					}
				editing.onBoxSelect?.invoke(touched)
				return@onPointerEvent
			}
			val index = gestureIndex
			val mode = gesture
			gesture = GraphGesture.NONE
			gestureIndex = -1
			if (index !in flat.indices) return@onPointerEvent
			when {
				mode == GraphGesture.CONNECT -> {
					val cx = event.mouseX.toInt() - canvasOrigin[0]
					val cy = event.mouseY.toInt() - canvasOrigin[1]
					// A port is a small target; landing anywhere on the node is enough, and
					// which end was grabbed already says which way the connection runs.
					val landed = portAt(cx, cy)
					val target = landed?.first ?: nodeAt(cx, cy)
					val carrying = gestureCarried >= 0

					// A connection pulled off its operand and dropped on nothing is let go.
					if (carrying && (target < 0 || target == index)) {
						editing.onDisconnect(flat[index].node, gestureSlot)
					} else if (target >= 0 && target != index) {
						// Carrying one moves it: the far end is what was already attached,
						// and it leaves the operand it came from.
						val producerIndex = if (carrying) gestureCarried else if (gestureFromInput) target else index
						val consumerIndex = if (carrying) target else if (gestureFromInput) index else target
						if (producerIndex != consumerIndex) {
							val producer = flat[producerIndex].node
							val consumer = flat[consumerIndex].node
							// A nodule landed on names that end's port; landing on the node
							// body names none and leaves it to the editor to place.
							val landedSlot = if (landed?.first == target) landed.third else -1
							val producerSlot = when {
								carrying -> gestureCarriedSlot
								gestureFromInput -> if (landed?.second == false) landedSlot else -1
								else -> gestureSlot
							}
							val consumerSlot = when {
								carrying -> if (landed?.second == true) landedSlot else -1
								gestureFromInput -> gestureSlot
								else -> if (landed?.second == true) landedSlot else -1
							}
							if (editing.canConnect(producer, producerSlot, consumer, consumerSlot)) {
								if (carrying) editing.onDisconnect(flat[index].node, gestureSlot)
								editing.onConnect(producer, producerSlot, consumer, consumerSlot)
							}
						}
					}
					gestureCarried = -1
					gestureCarriedSlot = 0
				}
				// A press that never travelled is a click, whichever button made it.
				mode == GraphGesture.MOVE && !gestureMoved ->
					editing.onNodeClick(flat[index].node, event.button, event.mouseX.toInt(), event.mouseY.toInt())
			}
		}

	PannableCanvas(
		modifier = modifier,
		state = state,
		backgroundLayers = backgroundLayers,
		panelTexture = panelTexture,
		panelVariant = panelVariant,
		panelContentPadding = panelContentPadding,
		extraButtons = buildList {
			val tidy = editing?.onTidy ?: return@buildList
			add(CanvasButton(draw = { left, top, hovered -> drawTidy(left, top, hovered) }, onClick = tidy))
		},
		onBackgroundClick = editing?.let { editor ->
			{ button, screenX, screenY, contentX, contentY ->
				// Clicks on a node have been handled already.
				if (nodeAt(contentX, contentY) < 0) editor.onBackgroundClick(button, screenX, screenY, contentX, contentY)
			}
		},
		gestures = editorGestures.then(gestures),
	) {
		Layout(
			name = "NodeTreeViewCanvas",
			measurePolicy = measurePolicy,
			renderer = object : Renderer {
				override fun render(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
					if (positioned.size != flat.size) return

					// Beneath everything else, so a halo reads as light around a node rather than as
					// a box laid over it.
					if (nodeHalo != null) for (i in flat.indices) {
						if (!visible(flat[i].node)) continue
						val halo = nodeHalo(flat[i].node)
						if (halo ushr 24 == 0) continue
						val p = positioned[i]
						val fill = (((halo ushr 24) * HALO_FILL_ALPHA).roundToInt() shl 24) or (halo and 0xFFFFFF)
						guiGraphics.fill(x + p[0] - HALO_SPREAD, y + p[1] - HALO_SPREAD, x + p[0] + p[2] + HALO_SPREAD, y + p[1] + p[3] + HALO_SPREAD, fill)
						guiGraphics.renderOutline(x + p[0] - HALO_SPREAD, y + p[1] - HALO_SPREAD, p[2] + HALO_SPREAD * 2, p[3] + HALO_SPREAD * 2, halo)
					}

					if (previousVisibility.size != flat.size) {
						previousVisibility.clear()
						repeat(flat.size) { previousVisibility += null }
					}
					val viewportLeft = state.originX
					val viewportTop = state.originY
					val viewportRight = viewportLeft + state.viewportWidth
					val viewportBottom = viewportTop + state.viewportHeight
					for (i in flat.indices) {
						val pos = positioned[i]
						val nodeLeft = x + pos[0]
						val nodeTop = y + pos[1]
						val visible = nodeLeft < viewportRight && nodeLeft + pos[2] > viewportLeft &&
								nodeTop < viewportBottom && nodeTop + pos[3] > viewportTop
						if (previousVisibility[i] != visible) {
							previousVisibility[i] = visible
							onVisibilityChanged(flat[i].node, visible)
						}
					}

					val flowPhase = ((System.currentTimeMillis() % FLOW_PERIOD_MS).toFloat() / FLOW_PERIOD_MS)
					val wavePhase = ((System.currentTimeMillis() % WAVE_PERIOD_MS).toFloat() / WAVE_PERIOD_MS)
					// Scale everything here, so that a connector takes the same path at any zoom. Only round at the
					// end, or the errors add up.
					val halfGap = maxOf(1, (columnGap * zoom / 2f).roundToInt())
					val detourMargin = maxOf(1, (DETOUR_MARGIN * zoom).roundToInt())
					val cornerRadius = SPLINE_CORNER_RADIUS * zoom
					fun detourClearanceY(minDepth: Int, maxDepth: Int, floor: Int): Int {
						var clearance = floor
						for (j in flat.indices) {
							val depth = flat[j].depth
							if (depth <= minDepth || depth >= maxDepth) continue
							val bottom = y + positioned[j][1] + positioned[j][3]
							if (bottom > clearance) clearance = bottom
						}
						return clearance
					}
					/** Whether there's a node in the way of a connector crossing these columns between two heights. */
					fun crossingBlocked(minDepth: Int, maxDepth: Int, bandTop: Int, bandBottom: Int): Boolean {
						if (maxDepth - minDepth <= 1) return false
						for (j in flat.indices) {
							val depth = flat[j].depth
							if (depth <= minDepth || depth >= maxDepth) continue
							val top = y + positioned[j][1] - detourMargin
							val bottom = y + positioned[j][1] + positioned[j][3] + detourMargin
							if (bottom >= bandTop && top <= bandBottom) return true
						}
						return false
					}
					val drawn = ArrayList<DrawnConnector>()
					for (i in flat.indices) {
						val flatNode = flat[i]
						if (flatNode.parents.isEmpty() && flatNode.hiddenParentCount == 0) continue
						val childPos = positioned[i]
						val childLeft = x + childPos[0]
						val childRight = childLeft + childPos[2]
						// Where the connector leaves if no output is named, and where stubs for missing parents start.
						val childMiddleY = y + childPos[1] + childPos[3] / 2
						val thickness = maxOf(1, (connectorThickness(flatNode.node) * zoom).roundToInt())
						val chosenStyle = connectorStyle(flatNode.node)
						val color = connectorColor(flatNode.node)
						val chosenAnimation = connectorAnimation(flatNode.node)
						val shape = connectorShape(flatNode.node)
						val direction = connectorDirection(flatNode.node)
						for (parentIndex in flatNode.parents) {
							val parentPos = positioned[parentIndex]
							val parentLeft = x + parentPos[0]
							val parentRight = parentLeft + parentPos[2]
							// One connector for each input this child is connected to.
							for (parentSlot in slotsOf(parentIndex, i).ifEmpty { listOf(-1) }) {
								// The input it's connected to, or the middle of the edge if none is named.
								val parentCenterY =
									if (parentSlot < 0) y + parentPos[1] + parentPos[3] / 2
									else y + portCenter(parentIndex, true, parentSlot)[1]
								// The output it leaves by.
								val childSlot =
									if (parentSlot < 0) -1 else editing?.producerOutput?.invoke(flat[parentIndex].node, parentSlot) ?: -1
								val childCenterY =
									if (childSlot < 0) childMiddleY else y + portCenter(i, false, childSlot)[1]
								val childFacesRight = childLeft <= parentLeft
								val childEdgeX = if (childFacesRight) childRight else childLeft
								val parentEdgeX = if (childFacesRight) parentLeft else parentRight
								val minDepth = minOf(flatNode.depth, flat[parentIndex].depth)
								val maxDepth = maxOf(flatNode.depth, flat[parentIndex].depth)
								val clearanceFloor = maxOf(childCenterY, parentCenterY)
								val detour = crossingBlocked(minDepth, maxDepth, minOf(childCenterY, parentCenterY), clearanceFloor)
								val clearanceY = if (detour) detourClearanceY(minDepth, maxDepth, clearanceFloor) else clearanceFloor
								val points = pointsFor(
									childEdgeX, childCenterY, parentEdgeX, parentCenterY,
									halfGap, detour, clearanceY, detourMargin,
								)
								val orientedPoints = if (direction == ConnectorDirection.PARENT_TO_CHILD) points.reversed() else points
								val childVisible = visible(flatNode.node)
								val parentVisible = visible(flat[parentIndex].node)
								if (showNodeHints && (!childVisible || !parentVisible)) {
									if (childVisible) {
										drawWavyStub(
											guiGraphics,
											childEdgeX.toFloat(), childCenterY.toFloat(),
											(parentEdgeX - childEdgeX).toFloat(), (parentCenterY - childCenterY).toFloat(),
											halfGap, thickness, color, wavePhase,
										)
									}
									if (parentVisible) {
										drawWavyStub(
											guiGraphics,
											parentEdgeX.toFloat(), parentCenterY.toFloat(),
											(childEdgeX - parentEdgeX).toFloat(), (childCenterY - parentCenterY).toFloat(),
											halfGap, thickness, color, wavePhase,
										)
									}
								} else {
									val parentNode = flat[parentIndex].node
									val animation = connectorAnimationAt?.invoke(flatNode.node, parentNode, parentSlot) ?: chosenAnimation
									val connectorColour = connectorColorAt?.invoke(flatNode.node, parentNode, parentSlot) ?: color
									val animPhase = if (animation == ConnectorAnimation.FLOWING) flowPhase else 0f
									drawn += DrawnConnector(
										i, parentIndex, parentSlot, childSlot, orientedPoints, thickness,
										connectorColour, chosenStyle, animation, animPhase, shape == ConnectorShape.SPLINE,
									)
								}
							}
						}
						if (flatNode.hiddenParentCount > 0) {
							val stubFacesRight = rootAlignment == RootAlignment.END
							val stubEdgeX = if (stubFacesRight) childRight else childLeft
							val stubDirection = if (stubFacesRight) 1f else -1f
							repeat(flatNode.hiddenParentCount) { index ->
								val angleSign = if (index % 2 == 0) 1 else -1
								drawWavyStub(
									guiGraphics,
									stubEdgeX.toFloat(), childMiddleY.toFloat(),
									stubDirection, 0f,
									halfGap, thickness, color, wavePhase, angleSign,
								)
							}
						}
					}

					val highlighted = highlightedConnectors(drawn, hoverPoint(x, y, mouseX, mouseY), x, y)
					fun draw(connector: DrawnConnector, thickness: Int, color: Int, style: ConnectorStyle, animation: ConnectorAnimation) {
						if (connector.spline) {
							drawSplinePolyline(guiGraphics, connector.points, thickness, color, style, animation, connector.animPhase, cornerRadius)
						} else {
							drawPolyline(guiGraphics, connector.points, thickness, color, style, animation, connector.animPhase)
						}
					}
					for ((index, connector) in drawn.withIndex()) {
						if (index in highlighted) continue
						val color = if (highlighted.isEmpty()) connector.color else dimmed(connector.color)
						draw(connector, connector.thickness, color, connector.style, connector.animation)
					}
					val halo = maxOf(1, zoom.roundToInt())
					for (index in highlighted) {
						val connector = drawn[index]
						draw(connector, connector.thickness + 2 * halo, HIGHLIGHT_HALO_COLOR, ConnectorStyle.SOLID, ConnectorAnimation.NONE)
					}
					for (index in highlighted) {
						val connector = drawn[index]
						draw(connector, connector.thickness, connector.color, connector.style, connector.animation)
					}
				}

				/** Draws the ports and the connection being dragged on top of the nodes. Other connectors go below them. */
				override fun renderAfterChildren(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
					val editor = editing ?: return
					if (positioned.size != flat.size) return
					val radius = maxOf(1, (PORT_RADIUS * zoom).roundToInt())

					if (editor.ports) {
						// All triangles point the way the graph flows, see [PortShape.TRIANGLE].
						val flowRight = rootAlignment == RootAlignment.END
						for (i in flat.indices) {
							if (!visible(flat[i].node)) continue
							val node = flat[i].node
							val inputsOnLeft = rootAlignment == RootAlignment.END
							for (slot in 0 until inputPorts(i)) {
								val c = portCenter(i, true, slot)
								drawPort(
									guiGraphics, x + c[0], y + c[1], radius, flowRight,
									editor.portShape(node, true, slot), editor.portColor(node, true, slot),
								)
								drawPortLabel(
									guiGraphics, editor.portLabel(node, true, slot),
									x + c[0], y + c[1], radius, inward = inputsOnLeft, zoom = zoom,
								)
							}
							for (slot in 0 until outputPorts(i)) {
								val c = portCenter(i, false, slot)
								drawPort(
									guiGraphics, x + c[0], y + c[1], radius, flowRight,
									editor.portShape(node, false, slot), editor.portColor(node, false, slot),
								)
								drawPortLabel(
									guiGraphics, editor.portLabel(node, false, slot),
									x + c[0], y + c[1], radius, inward = !inputsOnLeft, zoom = zoom,
								)
							}
						}
					}

					// The selection, outlined over each node it holds, and the box being drawn.
					for (i in flat.indices) {
						if (!visible(flat[i].node) || !editor.isSelected(flat[i].node)) continue
						val p = positioned[i]
						guiGraphics.renderOutline(x + p[0] - 2, y + p[1] - 2, p[2] + 4, p[3] + 4, SELECTION_COLOR)
					}
					if (gesture == GraphGesture.BOX) {
						val left = minOf(boxStartX, loosePointX)
						val top = minOf(boxStartY, loosePointY)
						val width = kotlin.math.abs(loosePointX - boxStartX)
						val height = kotlin.math.abs(loosePointY - boxStartY)
						guiGraphics.fill(x + left, y + top, x + left + width, y + top + height, SELECTION_FILL)
						guiGraphics.renderOutline(x + left, y + top, width, height, SELECTION_COLOR)
					}

					// The tooltip of the port under the mouse, on top of everything. Not during a drag, where it would
					// cover the ports.
					hoverPoint(x, y, mouseX, mouseY)?.let { (cx, cy) ->
						portAt(cx, cy)?.let { (index, input, slot) ->
							val lines = editor.portTooltip(flat[index].node, input, slot)
							if (lines.isNotEmpty()) {
								guiGraphics.renderComponentTooltip(Minecraft.getInstance().font, lines, mouseX, mouseY)
							}
						}
					}

					if (gesture != GraphGesture.CONNECT || gestureIndex !in flat.indices) return
					val from = if (gestureCarried >= 0) portCenter(gestureCarried, false, gestureCarriedSlot)
						else portCenter(gestureIndex, gestureFromInput, gestureSlot)
					// Red while it would be refused, so a connection that cannot be made says so
					// before it is let go rather than silently doing nothing.
					val over = portAt(loosePointX, loosePointY)?.first ?: nodeAt(loosePointX, loosePointY)
					val overPort = portAt(loosePointX, loosePointY)
					val allowed = over < 0 || over == gestureIndex || run {
						// The port under the mouse, or none if it's over the rest of the node.
						val landedSlot = if (overPort?.first == over) overPort.third else -1
						val carrying = gestureCarried >= 0
						val producerIndex = if (carrying) gestureCarried else if (gestureFromInput) over else gestureIndex
						val consumerIndex = if (carrying) over else if (gestureFromInput) gestureIndex else over
						val producerSlot = when {
							carrying -> gestureCarriedSlot
							gestureFromInput -> if (overPort?.second == false) landedSlot else -1
							else -> gestureSlot
						}
						val consumerSlot = when {
							carrying -> if (overPort?.second == true) landedSlot else -1
							gestureFromInput -> gestureSlot
							else -> if (overPort?.second == true) landedSlot else -1
						}
						producerIndex != consumerIndex &&
							editor.canConnect(flat[producerIndex].node, producerSlot, flat[consumerIndex].node, consumerSlot)
					}
					fillLine(
						guiGraphics,
						(x + from[0]).toFloat(), (y + from[1]).toFloat(),
						(x + loosePointX).toFloat(), (y + loosePointY).toFloat(),
						maxOf(1, (DEFAULT_LINE_THICKNESS * zoom).roundToInt()).toFloat(),
						if (allowed) PENDING_LINE_COLOR else REFUSED_LINE_COLOR,
					)
				}
			},
			modifier = if (editing == null) Modifier else Modifier
				.onGloballyPositioned { canvasOrigin[0] = it.x; canvasOrigin[1] = it.y },
			content = {
				for (flatNode in flat) ZoomedBox(zoom, nodeAnimation(flatNode.node), visible(flatNode.node)) { content(flatNode.node) }
			},
		)
	}
}

/** How far a [NodeTreeView] node's halo reaches out past the node, in pixels. */
private const val HALO_SPREAD = 3

/** The alpha of the inside of a halo, relative to its outline. */
private const val HALO_FILL_ALPHA = 0.4f

/** The outline drawn round a selected node and a selection box, packed ARGB. */
private const val SELECTION_COLOR = 0xFFFFD27A.toInt()

/** The wash inside a selection box, packed ARGB. */
private const val SELECTION_FILL = 0x33FFD27A

/** How far a box may be dragged, in pixels, and still count as a click on empty canvas. */
private const val BOX_CLICK_SLOP = 3

/** What is being dragged on a [NodeTreeView], see [NodeGraphEditing]. */
private enum class GraphGesture {
	/** Nothing of the graph's; the canvas beneath is free to pan. */
	NONE,

	/** Moving a node. */
	MOVE,

	/** Pulling a connection out of a port. */
	CONNECT,

	/** Drawing a selection box, see [NodeGraphEditing.onBoxSelect]. */
	BOX,
}

/** Draws the button that goes back to the automatic layout: a grid drawing together. */
private fun GuiGraphics.drawTidy(left: Int, top: Int, hovered: Boolean) {
	val ink = if (hovered) TIDY_INK_HOVERED else TIDY_INK
	// Four squares close to the middle, with a gap between them.
	for (right in booleanArrayOf(false, true)) {
		for (bottom in booleanArrayOf(false, true)) {
			val x0 = if (right) left + 7 else left + 3
			val y0 = if (bottom) top + 7 else top + 3
			fill(x0, y0, x0 + 2, y0 + 2, ink)
		}
	}
}

private const val TIDY_INK = 0xFFB8C4D0.toInt()

private const val TIDY_INK_HOVERED = 0xFFFFFFFF.toInt()

/**
 * How much wider than its content a node has to be to fit the labels of its ports, in screen pixels. There's room
 * for the longest label on both sides, because the content is centred.
 *
 * @param longestLabel the width of the longest label, before scaling
 * @param portRadius the radius of a port, in screen pixels
 * @param labelScale the size labels are drawn at
 */
fun resolveNodeLabelRoom(longestLabel: Int, portRadius: Int, labelScale: Float): Int =
	if (longestLabel <= 0) 0 else ((portRadius + PORT_LABEL_GAP + longestLabel * labelScale) * 2).roundToInt()

/**
 * How tall a node has to be for the labels of its ports not to overlap, in screen pixels.
 *
 * @param ports the number of ports on the side that has the most
 * @param lineHeight the height of a line of text, before scaling
 * @param labelScale the size labels are drawn at
 */
fun resolveNodeLabelHeight(ports: Int, lineHeight: Int, labelScale: Float): Int =
	if (ports <= 0) 0 else ((ports + 1) * (lineHeight * labelScale + PORT_LABEL_GAP)).roundToInt()

/** The extra width and the least height [node] needs for the labels of its ports, in screen pixels. */
private fun <T> portRoomFor(editor: NodeGraphEditing<T>, node: T, zoom: Float): Pair<Int, Int> {
	val font = Minecraft.getInstance().font
	val inputs = editor.inputCount(node).coerceAtLeast(0)
	val outputs = editor.outputCount(node).coerceAtLeast(0)

	fun named(count: Int, input: Boolean): List<Component> = (0 until count)
		.mapNotNull { editor.portLabel(node, input, it) }

	fun widest(count: Int, input: Boolean): Int = named(count, input).maxOfOrNull { font.width(it) } ?: 0

	// The inset is added to the height. Only ports with a label count, as the others can go next to the title.
	val inset = ((editor.portInset(node)) * zoom).roundToInt().coerceAtLeast(0)
	val longest = maxOf(widest(inputs, true), widest(outputs, false))
	if (longest == 0) return 0 to inset
	val labelled = maxOf(named(inputs, true).size, named(outputs, false).size)
	val radius = maxOf(1, (PORT_RADIUS * zoom).roundToInt())
	return resolveNodeLabelRoom(longest, radius, zoom * PORT_LABEL_SCALE) to
		(resolveNodeLabelHeight(labelled, font.lineHeight, zoom * PORT_LABEL_SCALE) + inset)
}

/** Draws the label of a port, inside the node, where no connectors can cross it. */
private fun drawPortLabel(
	guiGraphics: GuiGraphics,
	label: Component?,
	cx: Int,
	cy: Int,
	radius: Int,
	inward: Boolean,
	zoom: Float,
) {
	if (label == null) return
	val font = Minecraft.getInstance().font
	val scale = zoom * PORT_LABEL_SCALE
	val gap = radius + PORT_LABEL_GAP
	guiGraphics.pose().pushPose()
	guiGraphics.pose().scale(scale, scale, 1f)
	val width = font.width(label)
	val left = if (inward) (cx + gap) / scale else (cx - gap) / scale - width
	val top = cy / scale - font.lineHeight / 2f
	guiGraphics.drawString(font, label, left.roundToInt(), top.roundToInt(), PORT_LABEL_INK, false)
	guiGraphics.pose().popPose()
}

/**
 * Draws a port. Drawn row by row and not as a sprite, because its size changes with the zoom.
 *
 * @param radius half its width
 */
private fun drawPort(
	guiGraphics: GuiGraphics,
	cx: Int,
	cy: Int,
	radius: Int,
	flowRight: Boolean,
	shape: PortShape,
	color: Int,
) {
	val r = maxOf(1, radius)
	when (shape) {
		PortShape.SQUARE -> guiGraphics.fill(cx - r, cy - r, cx + r, cy + r, color)

		PortShape.CIRCLE -> for (dy in -r..r) {
			val half = sqrt((r * r - dy * dy).toFloat()).roundToInt()
			if (half > 0) guiGraphics.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color)
		}

		PortShape.DIAMOND -> for (dy in -r..r) {
			val half = r - abs(dy)
			if (half > 0) guiGraphics.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color)
		}

		// A circle without the inside of one that's a pixel smaller.
		PortShape.RING -> for (dy in -r..r) {
			val outer = sqrt((r * r - dy * dy).toFloat()).roundToInt()
			if (outer <= 0) continue
			val inner = sqrt(maxOf(0f, ((r - 1) * (r - 1) - dy * dy).toFloat())).roundToInt()
			if (inner <= 0) {
				guiGraphics.fill(cx - outer, cy + dy, cx + outer, cy + dy + 1, color)
			} else {
				guiGraphics.fill(cx - outer, cy + dy, cx - inner, cy + dy + 1, color)
				guiGraphics.fill(cx + inner, cy + dy, cx + outer, cy + dy + 1, color)
			}
		}

		// Widest at the back and a point at the front, so it reads as an arrowhead at four pixels.
		PortShape.TRIANGLE -> for (dy in -r..r) {
			val depth = r - abs(dy)
			if (depth <= 0) continue
			if (flowRight) guiGraphics.fill(cx - r, cy + dy, cx - r + depth * 2, cy + dy + 1, color)
			else guiGraphics.fill(cx + r - depth * 2, cy + dy, cx + r, cy + dy + 1, color)
		}
	}
}

/** The colour of port labels, dimmer than a node's title. */
private const val PORT_LABEL_INK = 0xFF9AA4B0.toInt()

/** The size of port labels compared to normal text. */
private const val PORT_LABEL_SCALE = 0.5f

/** How far a nodule's label sits from the nodule, in label pixels. */
private const val PORT_LABEL_GAP = 2

/** The radius of a port in pixels, before zoom. */
private const val PORT_RADIUS = 2

/** The colour of a connection being pulled but not yet let go. */
private const val PENDING_LINE_COLOR = 0xFFE8EEF5.toInt()

/** [PENDING_LINE_COLOR] for a pairing [NodeGraphEditing.canConnect] would refuse. */
private const val REFUSED_LINE_COLOR = 0xFFD64545.toInt()

/** The outline drawn around a hovered connector's route. */
private const val HIGHLIGHT_HALO_COLOR = 0xFFE8EEF5.toInt()

/** How much of its alpha a connector keeps while another one is highlighted. */
private const val DIMMED_ALPHA_FRACTION = 0.3f

/** How far from a connector, in content pixels before zoom, the pointer still counts as on it. */
private const val HOVER_REACH = 2f

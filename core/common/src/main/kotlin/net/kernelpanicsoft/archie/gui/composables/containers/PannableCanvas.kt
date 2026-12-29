package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import net.kernelpanicsoft.archie.gui.layer.LocalLayerManagerOrNull
import net.kernelpanicsoft.archie.gui.layout.Box
import net.kernelpanicsoft.archie.gui.modifiers.fillMaxSize
import net.kernelpanicsoft.archie.gui.modifiers.input.MouseButton
import net.kernelpanicsoft.archie.gui.modifiers.input.PointerEventType
import net.kernelpanicsoft.archie.gui.modifiers.input.onPointerEvent
import kotlin.math.abs
import kotlin.math.cos
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Constraints
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.clipToBounds
import net.kernelpanicsoft.archie.gui.modifiers.input.onDrag
import net.kernelpanicsoft.archie.gui.modifiers.input.onScroll
import net.kernelpanicsoft.archie.gui.modifiers.onGloballyPositioned
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.util.extension.BlitBlend
import net.kernelpanicsoft.archie.gui.util.extension.blitTiled
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.Util
import net.minecraft.resources.ResourceLocation
import kotlin.math.roundToInt
import kotlin.math.sin

/** The position and zoom of a [PannableCanvas]. Create it with [rememberPannableCanvasState]. */
@Stable
class PannableCanvasState {
	var panX by mutableStateOf(0)
	var panY by mutableStateOf(0)

	/** The zoom, from [MIN_ZOOM] to [MAX_ZOOM]. Change it with [zoomBy]. */
	var zoom by mutableStateOf(1f)
		private set

	/**
	 * Whether the canvas fills the screen. It then moves to a layer of its own, so this only works in Archie's screens.
	 */
	var fullscreen by mutableStateOf(false)

	/** Where the canvas is on the screen, needed to find what's under the mouse. */
	internal var originX = 0
	internal var originY = 0

	/**
	 * The area the canvas covers, as `left, top, width, height`, or `null` if it hasn't been laid out yet. Used by
	 * [CanvasExclusions].
	 */
	val screenBounds: IntArray?
		get() = if (viewportWidth <= 0 || viewportHeight <= 0) null
		else intArrayOf(originX, originY, viewportWidth, viewportHeight)

	/** The size of the visible part, in screen pixels. */
	internal var viewportWidth = 0
	internal var viewportHeight = 0

	/**
	 * Changes the zoom by [delta], keeping the point under the mouse in place.
	 *
	 * @param cursorScreenX the mouse's position on the screen
	 * @param cursorScreenY the mouse's position on the screen
	 */
	fun zoomBy(delta: Float, cursorScreenX: Int, cursorScreenY: Int) {
		val newZoom = (zoom + delta).coerceIn(MIN_ZOOM, MAX_ZOOM)
		if (newZoom == zoom) return
		val localX = cursorScreenX - originX - panX
		val localY = cursorScreenY - originY - panY
		val contentX = localX / zoom
		val contentY = localY / zoom
		panX -= ((contentX * newZoom) - localX).toInt()
		panY -= ((contentY * newZoom) - localY).toInt()
		zoom = newZoom
	}

	companion object {
		const val MIN_ZOOM = 0.4f
		const val MAX_ZOOM = 2.5f

		/** How much a step of the scroll wheel zooms. */
		const val ZOOM_STEP = 0.15f
	}
}

@Composable
fun rememberPannableCanvasState(): PannableCanvasState = remember { PannableCanvasState() }

/**
 * Sets whether a texture is smoothed when it isn't drawn at its own size. Minecraft doesn't smooth GUI textures, which
 * makes the lines of a grid come and go as it's scaled. Set each time it's drawn, as another layer may want it
 * differently.
 */
private fun smoothWhenResampled(texture: ResourceLocation, smooth: Boolean) {
	Minecraft.getInstance().textureManager.getTexture(texture).setFilter(smooth, false)
}

/** The size a tile of [layer] is drawn at, at least one pixel. See [LayerScaling]. */
fun resolveLayerTileSize(layer: CanvasLayer, zoom: Float): Int {
	val base = layer.tileSize.coerceAtLeast(1)
	val factor = when (layer.scaling) {
		LayerScaling.NONE -> 1f
		LayerScaling.LINEAR -> zoom
		LayerScaling.FRACTAL -> foldedIntoOneDoubling(zoom)
	}
	return (base * factor * layer.scale).roundToInt().coerceAtLeast(1)
}

/** Doubles or halves [zoom] until it's at least 1 and less than 2, for [LayerScaling.FRACTAL]. */
private fun foldedIntoOneDoubling(zoom: Float): Float {
	if (zoom <= 0f || !zoom.isFinite()) return 1f
	var factor = zoom
	while (factor >= 2f) factor /= 2f
	while (factor < 1f) factor *= 2f
	return factor
}

/**
 * How far a layer's texture is shifted, within one tile.
 *
 * @param panX how far the canvas has been moved, in pixels
 * @param panY how far the canvas has been moved, in pixels
 * @param seconds the time, for layers that drift. A double, as a float would become too coarse to move them smoothly.
 * @param zoom the canvas's zoom, which the size of a tile can depend on
 * @return the shift along `u` and `v`
 */
fun resolveLayerOffset(layer: CanvasLayer, panX: Int, panY: Int, seconds: Double, zoom: Float = 1f): FloatArray {
	val size = resolveLayerTileSize(layer, zoom)
	val panU = -(panX * layer.parallax).toDouble()
	val panV = -(panY * layer.parallax).toDouble()
	// The shift is along the texture's axes, so turn the pan to match. The drift is meant to follow them.
	val turned = layer.parallaxStyle == ParallaxStyle.ORTHOGONAL && layer.rotation != 0f
	val radians = if (turned) Math.toRadians(layer.rotation.toDouble()) else 0.0
	val alongU = if (turned) panU * cos(radians) - panV * sin(radians) else panU
	val alongV = if (turned) panU * sin(radians) + panV * cos(radians) else panV
	return floatArrayOf(
		Math.floorMod((alongU - layer.driftX * seconds).toLong(), size.toLong()).toFloat(),
		Math.floorMod((alongV - layer.driftY * seconds).toLong(), size.toLong()).toFloat(),
	)
}

/** Which way a turned [CanvasLayer] moves when the canvas is moved. */
enum class ParallaxStyle {
	/** Along its own axes, so at an angle. With several layers at different angles this adds depth. */
	RELATIVE,

	/** With the canvas, whatever its angle. Its drift still follows its own axes. */
	ORTHOGONAL,
}

/** How the zoom affects a [CanvasLayer]. */
enum class LayerScaling {
	/** Not at all, for something far away. */
	NONE,

	/**
	 * It grows and shrinks with the content, for a grid. Zoomed out very far, the tiles become single pixels. [FRACTAL]
	 * avoids that.
	 */
	LINEAR,

	/**
	 * Like [LINEAR], but tiles are never drawn smaller than their own size or more than twice as large. The texture has to
	 * look the same as four smaller copies of itself, as a plain grid does, or there's a jump each time the zoom doubles.
	 */
	FRACTAL,
}

/**
 * A background layer of a [PannableCanvas]. Several layers moving at different speeds give a sense of depth.
 *
 * @property texture the texture, repeated over the whole canvas
 * @property tint a colour to multiply it with, as ARGB. The alpha is the layer's opacity.
 * @property blend how it's combined with the layers below. [BlitBlend.ADDITIVE] suits stars.
 * @property rotation how far it's turned clockwise, in degrees
 * @property tileSize the size of the texture, in pixels
 * @property parallax how fast it moves compared to the content: 1 for the same speed, 0 for not at all
 * @property driftX how fast it moves right by itself, in pixels per second
 * @property driftY how fast it moves down by itself, in pixels per second
 * @property scale how large it's drawn compared to [tileSize]
 * @property parallaxStyle which way it moves with the canvas, if it's turned
 */
data class CanvasLayer(
	val texture: ResourceLocation,
	val tileSize: Int = 32,
	val tint: Int = -1,
	val parallax: Float = 1f,
	val driftX: Float = 0f,
	val driftY: Float = 0f,
	val rotation: Float = 0f,
	val blend: BlitBlend = BlitBlend.ALPHA,
	val parallaxStyle: ParallaxStyle = ParallaxStyle.RELATIVE,
	val scaling: LayerScaling = LayerScaling.NONE,
	val scale: Float = 1f,
) {
	companion object {
		/**
		 * The background of the end portal: the sky and 15 layers of stars. The colours, sizes and angles are those of
		 * Minecraft's shader, `rendertype_end_portal.fsh`. That's 16 layers to draw, which is fine for a screen.
		 *
		 * @param parallax how fast the nearest layer moves compared to the content, with the others slower. 0 for none.
		 */
		fun endPortal(parallax: Float = 0.45f): List<CanvasLayer> = buildList {
			// The shader starts with the sky and adds the stars to it.
			add(
				CanvasLayer(
					texture = END_SKY,
					tileSize = 128,
					tint = 0xFF000000.toInt() or END_PORTAL_COLORS[0],
					parallax = parallax * 0.1f,
				),
			)
			for (layer in 1..END_PORTAL_LAYERS) {
				// The shader scales the coordinates, so a larger number means smaller stars.
				val scale = (4.5f - layer / 4f) * 2f
				add(
					CanvasLayer(
						texture = END_PORTAL,
						tileSize = (END_PORTAL_TILE / scale).roundToInt().coerceAtLeast(8),
						tint = 0xFF000000.toInt() or END_PORTAL_COLORS[layer - 1],
						parallax = parallax * (0.1f + 0.9f * layer / END_PORTAL_LAYERS),
						driftY = -(2f + layer / 1.5f) * 1.5f,
						rotation = (layer * layer * 4321f + layer * 9f) * 2f,
						blend = BlitBlend.ADDITIVE,
						// Or each layer would slide a different way when the canvas is moved.
						parallaxStyle = ParallaxStyle.ORTHOGONAL,
					),
				)
			}
		}

		/** The end portal's sky. */
		val END_SKY: ResourceLocation = ResourceLocation.withDefaultNamespace("textures/environment/end_sky.png")

		/** The end portal's stars, on black. */
		val END_PORTAL: ResourceLocation = ResourceLocation.withDefaultNamespace("textures/entity/end_portal.png")

		/** How many layers of stars the end portal has. */
		const val END_PORTAL_LAYERS = 15

		/** The size of [END_PORTAL] at the shader's scale of 1. */
		private const val END_PORTAL_TILE = 2048f

		/** The colour of each layer of stars, as RGB. They're dark because the layers are added up. */
		private val END_PORTAL_COLORS = intArrayOf(
			0x06191C, 0x031817, 0x071A1A, 0x0C1C1D,
			0x111E19, 0x101620, 0x161D2A, 0x192717,
			0x1B2132, 0x191C30, 0x222326, 0x123E3C,
			0x322437, 0x0C5052, 0x34634D, 0x1550A9,
		)
	}
}

/**
 * A view of something larger, which can be dragged around and zoomed with the scroll wheel.
 *
 * The canvas only keeps track of the zoom. The content has to apply it, as [NodeTreeView] does.
 *
 * @param modifier sets the size and position
 * @param state the position and zoom
 * @param backgroundLayers the background, starting at the back. For one that doesn't move, use [modifier].
 * @param panelTexture the theme texture of the frame
 * @param panelVariant the variant of the frame, or `null` for no frame
 * @param panelContentPadding the space between the frame and the canvas, which keeps it out of rounded corners
 * @param gestures input handlers for the canvas, called before its own. If one consumes a press, the canvas isn't
 *   dragged. Unlike [modifier], these also work in full screen.
 * @param onBackgroundClick called when the canvas is clicked where nothing else takes it, with the button and the point
 *   both on the screen and in the content. The left button only counts if the mouse didn't move.
 * @param fullscreenButton whether there's a button for full screen
 * @param extraButtons more buttons for the corner
 * @param content what's on the canvas
 */
@Composable
fun PannableCanvas(
	modifier: Modifier = Modifier,
	state: PannableCanvasState = rememberPannableCanvasState(),
	backgroundLayers: List<CanvasLayer> = emptyList(),
	panelTexture: String = "surface",
	panelVariant: String? = "inset_transparent",
	panelContentPadding: Int = 2,
	onBackgroundClick: ((button: Int, screenX: Int, screenY: Int, contentX: Int, contentY: Int) -> Unit)? = null,
	fullscreenButton: Boolean = true,
	extraButtons: List<CanvasButton> = emptyList(),
	gestures: Modifier = Modifier,
	content: @Composable () -> Unit,
) {
	val currentGestures by rememberUpdatedState(gestures)
	// To tell a click from a drag when the button is released.
	val pressOrigin = remember { intArrayOf(0, 0) }
	val pressed = remember { booleanArrayOf(false) }
	// Stored, because drawing and input happen outside composition.
	val showToggle = remember { booleanArrayOf(false) }
	// The corner buttons, from right to left. Stored for the same reason.
	val cornerButtons = remember { mutableListOf<CanvasButton>() }
	// Where each button was last drawn. Clicks are checked against this, so that they can't disagree.
	val cornerRects = remember { mutableListOf<IntArray>() }
	val inset = if (panelVariant != null) panelContentPadding else 0
	val measurePolicy = remember(inset) {
		MeasurePolicy { _, measurables, constraints ->
			val placeable = measurables.firstOrNull()?.measure(Constraints(minWidth = 0, maxWidth = Int.MAX_VALUE, minHeight = 0, maxHeight = Int.MAX_VALUE))
			val rawWidth = if (constraints.maxWidth != Int.MAX_VALUE) constraints.maxWidth else (placeable?.width ?: 0)
			val rawHeight = if (constraints.maxHeight != Int.MAX_VALUE) constraints.maxHeight else (placeable?.height ?: 0)
			val width = (rawWidth - inset * 2).coerceAtLeast(0)
			val height = (rawHeight - inset * 2).coerceAtLeast(0)
			MeasureResult(width, height) {
				placeable?.placeAt(state.panX, state.panY)
			}
		}
	}

	val canvas: @Composable (Modifier) -> Unit = remember {{ canvasModifier ->
		Layout(
			name = "PannableCanvas",
			measurePolicy = measurePolicy,
			renderer = object : Renderer
			{
				override fun render(
					node: UINode,
					x: Int,
					y: Int,
					guiGraphics: GuiGraphics,
					mouseX: Int,
					mouseY: Int,
					partialTick: Float
				)
				{
					state.viewportWidth = node.width
					state.viewportHeight = node.height
					guiGraphics.enableScissor(x, y, x + node.width, y + node.height)
					// Back to front, each over the last. A tint carrying an alpha is what lets a
					// layer show what is behind it, so the order is the whole of the compositing.
					val elapsed = Util.getMillis() / 1000.0
					for (layer in backgroundLayers)
					{
						val size = resolveLayerTileSize(layer, state.zoom)
						// Without smoothing, thin lines disappear at some sizes.
						smoothWhenResampled(layer.texture, size != layer.tileSize.coerceAtLeast(1))
						val offset = resolveLayerOffset(layer, state.panX, state.panY, elapsed, state.zoom)
						val u = offset[0]
						val v = offset[1]
						val red = ((layer.tint ushr 16) and 0xFF) / 255f
						val green = ((layer.tint ushr 8) and 0xFF) / 255f
						val blue = (layer.tint and 0xFF) / 255f
						val alpha = ((layer.tint ushr 24) and 0xFF) / 255f
						guiGraphics.blitTiled(
							layer.texture, x, y, u, v, node.width, node.height, size, size,
							red, green, blue, alpha, layer.rotation, layer.blend,
						)
					}
				}

				override fun renderAfterChildren(
					node: UINode,
					x: Int,
					y: Int,
					guiGraphics: GuiGraphics,
					mouseX: Int,
					mouseY: Int,
					partialTick: Float
				)
				{
					guiGraphics.disableScissor()
					// After the scissor is lifted and after the content, so it sits over the graph
					// and is never clipped by the pan.
					cornerRects.clear()
					for ((index, corner) in cornerButtons.withIndex()) {
						val left = x + node.width - (FULLSCREEN_BUTTON_SIZE + FULLSCREEN_BUTTON_INSET) * (index + 1)
						val top = y + FULLSCREEN_BUTTON_INSET
						cornerRects += intArrayOf(left, top)
						val hovered = mouseX >= left && mouseX < left + FULLSCREEN_BUTTON_SIZE &&
							mouseY >= top && mouseY < top + FULLSCREEN_BUTTON_SIZE
						guiGraphics.fill(left, top, left + FULLSCREEN_BUTTON_SIZE, top + FULLSCREEN_BUTTON_SIZE,
							if (hovered) TOGGLE_BACKGROUND_HOVERED else TOGGLE_BACKGROUND)
						corner.draw(guiGraphics, left, top, hovered)
					}
				}
			},
			modifier = canvasModifier
				// What's cut off shouldn't be clickable either.
				.clipToBounds()
				.onGloballyPositioned { state.originX = it.x; state.originY = it.y }
				.onPointerEvent<UINode>(PointerEventType.PRESS) { _, event ->
					val pressX = event.mouseX.toInt()
					val pressY = event.mouseY.toInt()

					// Use the position on the screen. The node's own is relative to its parent.
					for ((index, rect) in cornerRects.withIndex()) {
						val corner = cornerButtons.getOrNull(index) ?: continue
						if (pressX >= rect[0] && pressX < rect[0] + FULLSCREEN_BUTTON_SIZE &&
							pressY >= rect[1] && pressY < rect[1] + FULLSCREEN_BUTTON_SIZE
						) {
							corner.onClick()
							event.consume()
							return@onPointerEvent
						}
					}
				}
				.then(currentGestures)
				.onDrag<UINode> { _, event -> state.panX += event.dragX.toInt(); state.panY += event.dragY.toInt() }
				.onScroll<UINode> { _, event ->
					state.zoomBy(
						(event.scrollY * PannableCanvasState.ZOOM_STEP).toFloat(),
						event.mouseX.toInt(),
						event.mouseY.toInt()
					)
				}
				.onPointerEvent<UINode>(PointerEventType.PRESS) { _, event ->
					val pressX = event.mouseX.toInt()
					val pressY = event.mouseY.toInt()
					val handler = onBackgroundClick ?: return@onPointerEvent
					// Other buttons don't drag, so a press is a click. Don't wait for the release, which may only go to
					// whatever took the press.
					if (event.button != MouseButton.LEFT) {
						handler(event.button, pressX, pressY, pressX - state.originX - state.panX, pressY - state.originY - state.panY)
						event.consume()
						return@onPointerEvent
					}
					// Could be a click or a drag, so don't consume it. Decided on release.
					pressed[0] = true
					pressOrigin[0] = pressX
					pressOrigin[1] = pressY
				}
				// Global, because the press wasn't consumed and a normal release might not arrive.
				.onPointerEvent<UINode>(PointerEventType.GLOBAL_RELEASE) { canvasNode, event ->
					val handler = onBackgroundClick
					if (handler == null || !pressed[0]) return@onPointerEvent
					pressed[0] = false
					val releaseX = event.mouseX.toInt()
					val releaseY = event.mouseY.toInt()
					// A pan that happens to end where it started is still a pan, but nothing a
					// player does by hand lands inside this margin by accident.
					if (abs(releaseX - pressOrigin[0]) > CLICK_SLOP || abs(releaseY - pressOrigin[1]) > CLICK_SLOP) return@onPointerEvent
					val inside = releaseX >= state.originX && releaseX < state.originX + canvasNode.width &&
						releaseY >= state.originY && releaseY < state.originY + canvasNode.height
					if (!inside) return@onPointerEvent
					handler(event.button, releaseX, releaseY, releaseX - state.originX - state.panX, releaseY - state.originY - state.panY)
				},
			content = content,
		)
	}}

	val layerManager = LocalLayerManagerOrNull.current
	val canGoFullscreen = layerManager != null

	// Tell the recipe viewers this space is taken, for as long as this canvas is on screen.
	val hostScreen = Minecraft.getInstance()?.screen
	DisposableEffect(hostScreen, state) {
		if (hostScreen == null) return@DisposableEffect onDispose { }
		CanvasExclusions.register(hostScreen, state)
		onDispose { CanvasExclusions.unregister(hostScreen, state) }
	}
	showToggle[0] = fullscreenButton && canGoFullscreen
	cornerButtons.clear()
	if (showToggle[0]) {
		cornerButtons += CanvasButton(
			draw = { left, top, hovered -> drawFullscreenToggle(left, top, state.fullscreen, hovered) },
			onClick = { state.fullscreen = !state.fullscreen },
		)
	}
	cornerButtons += extraButtons

	/**
	 * The canvas with its frame.
	 *
	 * The corner buttons are drawn by the canvas and aren't widgets. A widget would be aligned to the whole content, which
	 * can be much larger than the view.
	 */
	val framed: @Composable (Modifier) -> Unit = { frameModifier ->
		if (panelVariant != null) {
			Surface(modifier = frameModifier, texture = panelTexture, variant = panelVariant, drawOverContent = true, contentAlignment = Alignment.Center) {
				canvas(Modifier)
			}
		} else {
			canvas(frameModifier)
		}
	}

	// In full screen the canvas is in its own layer. An empty box keeps its place in the menu.
	if (state.fullscreen && canGoFullscreen) {
		Box(modifier = modifier) {}
	} else {
		framed(modifier)
	}

	DisposableEffect(state.fullscreen, layerManager) {
		if (!state.fullscreen || layerManager == null) return@DisposableEffect onDispose { }
		val dismiss = layerManager.push {
			// Escape closes the whole screen, so leaving full screen is up to the corner button.
			Box(modifier = Modifier.fillMaxSize()) {
				framed(Modifier.fillMaxSize())
			}
		}
		onDispose { dismiss() }
	}
}

/**
 * Draws the full screen button: four corner brackets, pointing outwards to enlarge and inwards to go back. The font's
 * symbols for this aren't in every resource pack.
 *
 * @param expanded whether the canvas is in full screen
 * @param hovered whether the mouse is over it
 */
private fun GuiGraphics.drawFullscreenToggle(left: Int, top: Int, expanded: Boolean, hovered: Boolean) {
	val size = FULLSCREEN_BUTTON_SIZE
	val ink = if (hovered) TOGGLE_INK_HOVERED else TOGGLE_INK
	// The brackets move towards the middle instead of pointing the other way, which wouldn't fit.
	val inset = if (expanded) TOGGLE_INSET_EXPANDED else TOGGLE_INSET_COLLAPSED
	for (right in booleanArrayOf(false, true)) {
		for (bottom in booleanArrayOf(false, true)) {
			val cornerX = if (right) left + size - 1 - inset else left + inset
			val cornerY = if (bottom) top + size - 1 - inset else top + inset
			val runX = if (right) -TOGGLE_ARM else TOGGLE_ARM
			val runY = if (bottom) -TOGGLE_ARM else TOGGLE_ARM
			fill(minOf(cornerX, cornerX + runX), cornerY, maxOf(cornerX, cornerX + runX), cornerY + 1, ink)
			fill(cornerX, minOf(cornerY, cornerY + runY), cornerX + 1, maxOf(cornerY, cornerY + runY), ink)
		}
	}
}

/**
 * A button in the corner of a [PannableCanvas].
 *
 * @property draw draws its icon, given the left and top edge on the screen
 * @property onClick called when it's clicked
 */
class CanvasButton(
	val draw: GuiGraphics.(left: Int, top: Int, hovered: Boolean) -> Unit,
	val onClick: () -> Unit,
)

/** The background of a corner button. */
private const val TOGGLE_BACKGROUND = 0xA0101418.toInt()

private const val TOGGLE_BACKGROUND_HOVERED = 0xC0202832.toInt()

private const val TOGGLE_INK = 0xFFB8C4D0.toInt()

private const val TOGGLE_INK_HOVERED = 0xFFFFFFFF.toInt()

/** How far the brackets are from the edge when not in full screen. */
private const val TOGGLE_INSET_COLLAPSED = 1

/** The same while expanded, pulled toward the middle so the pair reads as "shrink". */
private const val TOGGLE_INSET_EXPANDED = 3

/** How long each bracket arm runs from its corner. */
private const val TOGGLE_ARM = 4

/** How far the corner buttons are from the edge of the canvas. */
private const val FULLSCREEN_BUTTON_INSET = 2

/** The size of a corner button. */
private const val FULLSCREEN_BUTTON_SIZE = 12

/** How far the mouse can move during a press for it to still be a click. */
private const val CLICK_SLOP = 2


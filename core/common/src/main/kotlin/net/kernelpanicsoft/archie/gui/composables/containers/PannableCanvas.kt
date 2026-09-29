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

/**
 * Mutable pan/zoom state for a [PannableCanvas] - create via [rememberPannableCanvasState] to
 * survive recomposition.
 */
@Stable
class PannableCanvasState {
	var panX by mutableStateOf(0)
	var panY by mutableStateOf(0)

	/** Current zoom factor, clamped to [MIN_ZOOM]/[MAX_ZOOM] - `1f` is unzoomed. Set via [zoomBy], not directly, so a change always keeps [zoomBy]'s own cursor-anchored point stationary rather than silently re-centering the view. */
	var zoom by mutableStateOf(1f)
		private set

	/**
	 * Whether this canvas is currently filling the screen.
	 *
	 * A canvas inline in a menu is as big as the menu has room for, which for a graph of any size is
	 * not big. Set this and the same canvas - the same pan, the same zoom, the same content - is
	 * hosted in a full-screen layer over the screen instead, and clearing it puts it back. The
	 * corner button [PannableCanvas] draws is what usually does both.
	 *
	 * Has no effect on a canvas composed outside a screen that has a
	 * [net.kernelpanicsoft.archie.gui.layer.LayerStackManager], since there is nowhere to host it.
	 */
	var fullscreen by mutableStateOf(false)

	/** This canvas's own absolute screen position, tracked via [Modifier.onGloballyPositioned] each layout pass - [zoomBy] needs it to convert a cursor's screen position into this canvas's own local space. */
	internal var originX = 0
	internal var originY = 0

	/**
	 * The rectangle this canvas currently occupies on screen, as `left, top, width, height`, or
	 * `null` before it has been laid out.
	 *
	 * Public because something outside the composition needs it: a recipe viewer has to be told
	 * which part of the screen belongs to the canvas so it keeps its own buttons out of it - see
	 * [CanvasExclusions]. A canvas taken full screen owns the lot, and a viewer that carried on
	 * drawing over the corner would be taking the clicks meant for it.
	 */
	val screenBounds: IntArray?
		get() = if (viewportWidth <= 0 || viewportHeight <= 0) null
		else intArrayOf(originX, originY, viewportWidth, viewportHeight)

	/** This canvas's own fixed viewport size in screen pixels, captured each render pass - together with [originX]/[originY], the visible window a caller (see [NodeTreeView]'s own `onVisibilityChanged`) checks a content-space rectangle against to know whether it's actually scrolled into view right now. */
	internal var viewportWidth = 0
	internal var viewportHeight = 0

	/**
	 * Adjusts [zoom] by [delta] (a scroll wheel notch, typically), keeping whatever content point
	 * currently sits under ([cursorScreenX],[cursorScreenY]) - absolute screen coordinates, e.g. a
	 * [net.kernelpanicsoft.archie.gui.modifiers.input.ScrollEvent]'s own `mouseX`/`mouseY` -
	 * visually stationary, the same "zoom toward the cursor" behavior a map or image viewer uses,
	 * rather than always zooming around the canvas's own top-left corner.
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

		/** [zoomBy]'s own default step per scroll notch - see [PannableCanvas]'s own `onScroll` wiring. */
		const val ZOOM_STEP = 0.15f
	}
}

@Composable
fun rememberPannableCanvasState(): PannableCanvasState = remember { PannableCanvasState() }

/**
 * Asks [texture] to be sampled smoothly, or squarely, according to [smooth].
 *
 * Minecraft leaves a GUI texture on nearest sampling, which is right for art drawn at the size it
 * was made and wrong for anything else: shrinking a grid that way keeps whichever pixels the ratio
 * lands on and drops the rest, so lines come and go as the scale moves rather than thinning evenly.
 *
 * Set per draw rather than once at load, because the same texture may be wanted either way, and a
 * texture parameter is cheap beside the blits that follow it.
 */
private fun smoothWhenResampled(texture: ResourceLocation, smooth: Boolean) {
	Minecraft.getInstance().textureManager.getTexture(texture).setFilter(smooth, false)
}

/**
 * How big one tile of [layer] is drawn at [zoom] - see [LayerScaling].
 *
 * At least one pixel, since a tile of none is a division by nothing and a backdrop that vanishes.
 */
fun resolveLayerTileSize(layer: CanvasLayer, zoom: Float): Int {
	val base = layer.tileSize.coerceAtLeast(1)
	val factor = when (layer.scaling) {
		LayerScaling.NONE -> 1f
		LayerScaling.LINEAR -> zoom
		LayerScaling.FRACTAL -> foldedIntoOneDoubling(zoom)
	}
	return (base * factor * layer.scale).roundToInt().coerceAtLeast(1)
}

/**
 * [zoom] halved or doubled until it lands within one doubling of itself - `1f` up to but not
 * including `2f`.
 *
 * What makes [LayerScaling.FRACTAL] cost the same at every zoom: the tile drawn is always between
 * its own size and twice it, however far the canvas has been zoomed, and a tile that is a 2x2 of
 * itself is the same picture at either end.
 */
private fun foldedIntoOneDoubling(zoom: Float): Float {
	if (zoom <= 0f || !zoom.isFinite()) return 1f
	var factor = zoom
	while (factor >= 2f) factor /= 2f
	while (factor < 1f) factor *= 2f
	return factor
}

/**
 * Where [layer] samples from: how far its texture is shifted, wrapped into one tile.
 *
 * In doubles, and wrapped only at the end - a drift is pixels per second against a clock that has
 * been running since the game started, and folding that into a float would have the slowest layers
 * stepping rather than sliding after an hour.
 *
 * An offset is applied in the texture's own space while what is drawn through it has already been
 * turned, so a turned layer's motion follows its own angle. [ParallaxStyle.ORTHOGONAL] turns the
 * pan by the same amount first, at which point the two cancel and panning moves the layer square to
 * the screen. Only the pan: a drift is the layer's own movement and keeps the layer's own axes.
 * Turned before wrapping, since turning mixes the two axes and only the result is periodic.
 *
 * @param panX how far the canvas has been panned, in pixels.
 * @param panY as [panX], vertically.
 * @param seconds how long the drift has been running.
 * @param zoom what the canvas is zoomed to, which decides how big a tile is - see
 *   [resolveLayerTileSize]. An offset wraps within one tile, so it has to be the same tile the
 *   layer is actually drawn at or the backdrop slides against itself.
 * @return the `u` and `v` offsets, each within one tile.
 */
fun resolveLayerOffset(layer: CanvasLayer, panX: Int, panY: Int, seconds: Double, zoom: Float = 1f): FloatArray {
	val size = resolveLayerTileSize(layer, zoom)
	val panU = -(panX * layer.parallax).toDouble()
	val panV = -(panY * layer.parallax).toDouble()
	// Only the pan is turned. A drift is the layer's own movement and belongs to the layer's own
	// axes - a starfield rises the way it is angled - while panning is the viewer moving, which an
	// orthogonal layer answers squarely however it happens to be turned.
	val turned = layer.parallaxStyle == ParallaxStyle.ORTHOGONAL && layer.rotation != 0f
	val radians = if (turned) Math.toRadians(layer.rotation.toDouble()) else 0.0
	val alongU = if (turned) panU * cos(radians) - panV * sin(radians) else panU
	val alongV = if (turned) panU * sin(radians) + panV * cos(radians) else panV
	return floatArrayOf(
		Math.floorMod((alongU - layer.driftX * seconds).toLong(), size.toLong()).toFloat(),
		Math.floorMod((alongV - layer.driftY * seconds).toLong(), size.toLong()).toFloat(),
	)
}

/**
 * Which way a [CanvasLayer] moves when the canvas is panned.
 *
 * Only matters for a layer that is also turned ([CanvasLayer.rotation]). The offset a pan produces
 * is applied in the texture's own space, while what is drawn through it has been turned - so by
 * default a layer's motion is turned with it.
 */
enum class ParallaxStyle {
	/**
	 * The layer moves along its own axes, so a turned layer slides at an angle to the pan.
	 *
	 * What a stack of one texture at several angles wants: each layer drifting its own way is half
	 * of why the stack reads as depth rather than as one picture repeated.
	 */
	RELATIVE,

	/**
	 * Panning moves the layer with the camera whatever angle it is drawn at.
	 *
	 * The pan is turned to match the sampling before it is applied, so the two cancel: the texture
	 * stays turned and follows the viewport squarely. For a backdrop whose pattern should be angled
	 * but which should not appear to slide sideways when the canvas is dragged straight.
	 *
	 * [CanvasLayer.driftX]/[CanvasLayer.driftY] are unaffected either way - a drift is the layer's
	 * own movement, and a turned layer drifts the way it is turned.
	 */
	ORTHOGONAL,
}

/**
 * Whether a [CanvasLayer] grows and shrinks with the canvas's zoom, and how.
 *
 * A backdrop is not content, so following the zoom is a choice rather than the obvious answer: a
 * starfield is meant to be far away and should barely move, while a grid drawn to measure the thing
 * in front of it stops measuring anything the moment the two disagree.
 */
enum class LayerScaling {
	/**
	 * The layer is drawn at its own size whatever the zoom.
	 *
	 * Right for anything standing in for distance - a backdrop that ignores the zoom reads as
	 * something too far off for the zoom to reach.
	 */
	NONE,

	/**
	 * One tile grows exactly as the content does.
	 *
	 * What a grid wants over any zoom a player is likely to sit at: a square behind a node stays
	 * the same square behind that node. Taken far enough it runs out either way - tiles become
	 * single pixels zoomed out, or fill the viewport zoomed in - which is what [FRACTAL] is for.
	 */
	LINEAR,

	/**
	 * As [LINEAR], but folded back into one doubling, so it never runs out.
	 *
	 * Only sound where a tile is a 2x2 of itself - a plain grid is - because what is really drawn
	 * is the tile at some power of two of its size, chosen so what is on screen is always between
	 * one tile and two. A pattern that is its own quadrant cannot show where that choice changed,
	 * so the layer scales with the content forever at a constant cost.
	 *
	 * A tile that is only roughly its own quadrant - a grid whose lines are weighted by depth, say
	 * - will show its weights shift by one step as each doubling is crossed. Still continuous,
	 * still cheap, but no longer invisible.
	 */
	FRACTAL,
}

/**
 * One layer of a [PannableCanvas]'s backdrop: a tiling texture, how fast it moves, and what it is
 * tinted.
 *
 * Several of these stacked are how a canvas gets depth. Each moves at its own [parallax] rate, so a
 * distant layer trails a near one as the canvas is panned; each may also [driftX]/[driftY] on its
 * own, which is what a starfield needs - stars move because they are stars, not only because the
 * player dragged something.
 *
 * @property texture tiled across the whole viewport, sampled with wrapping.
 * @property tint packed ARGB applied to [texture]. Its **alpha is how much of this layer reaches
 *   the screen**, so a stack is composited by tinting rather than by any separate opacity. `-1`
 *   draws the texture unmodified and fully opaque, which for an [BlitBlend.ALPHA] layer above the
 *   first means hiding everything below it.
 * @property blend how this layer combines with the ones under it. [BlitBlend.ADDITIVE] is what a
 *   starfield wants - several dim layers summing into a bright one - and is how vanilla's own end
 *   portal gets its depth out of one texture.
 * @property rotation how far this layer's texture is turned, clockwise in degrees. The drawn area
 *   does not move; what shows through it turns. Layers at different angles stop a stack of one
 *   texture reading as the same picture at several sizes.
 * @property tileSize also this layer's **scale**: the texture is sampled with wrapping at this
 *   period, so a larger value draws it bigger and a smaller one repeats it more often. Stacking one
 *   texture at several sizes is half of what makes a backdrop read as deep.
 * @property parallax how fast this layer moves relative to the content - `1f` is exact lockstep,
 *   below that trails behind, `0f` pins it to the viewport, and above `1f` runs ahead of the
 *   content the way something between the viewer and the page would.
 * @property driftX how fast this layer slides right on its own, in pixels per second, regardless of
 *   panning. Negative slides left.
 * @property driftY as [driftX], downward.
 * @property scale how big a tile is drawn relative to [tileSize], before any zoom scaling. Kept
 *   apart from [tileSize] because that is what the texture *is* - halving it to draw the layer
 *   smaller tells this canvas the art is 16 pixels when it is 32, and the one thing that could
 *   smooth the resampling is knowing it is happening at all.
 * @property parallaxStyle whether *panning* moves this layer along its own angle or the screen's -
 *   see [ParallaxStyle]. Never affects [driftX]/[driftY], which are the layer's own movement and
 *   always follow the angle it is drawn at.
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
		 * The end portal's own backdrop, as canvas layers: the void, and fifteen starfields summed
		 * over it.
		 *
		 * Taken from the shader vanilla draws that effect with
		 * (`assets/minecraft/shaders/core/rendertype_end_portal.fsh`) rather than approximated -
		 * its colour table, its per-layer scale, and its per-layer rotation, so a canvas using this
		 * reads as that effect and not as something resembling it. The two departures are both
		 * because this is a pannable canvas and that is a block face: the drift is expressed per
		 * second rather than against the shader's own clock, and the layers are given a parallax
		 * spread so panning across them reads as depth. Pass `parallax = 0f` for neither.
		 *
		 * Every starfield pans [ParallaxStyle.ORTHOGONAL]ly: the angles are there to stop one
		 * texture reading as itself repeated, and dragging the canvas should not send the stack
		 * sliding fifteen different ways. Each layer still rises along its own angle, which is the
		 * drift, and is what the effect is made of.
		 *
		 * Sixteen blits. Cheap for a screen, and not something to put behind a world.
		 *
		 * @param parallax how much the nearest layer trails the content; the rest are spread below
		 *   it. `0f` pins the whole stack to the viewport, which is what the portal itself does.
		 */
		fun endPortal(parallax: Float = 0.45f): List<CanvasLayer> = buildList {
			// The void first, laid down plainly - the shader seeds its own colour with one sample of
			// this before the loop it then adds into.
			add(
				CanvasLayer(
					texture = END_SKY,
					tileSize = 128,
					tint = 0xFF000000.toInt() or END_PORTAL_COLORS[0],
					parallax = parallax * 0.1f,
				),
			)
			for (layer in 1..END_PORTAL_LAYERS) {
				// The shader's own scale, inverted: it scales the *sampling*, so a larger number
				// there covers more texture and draws smaller stars - which here is a shorter tile.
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
						// The angles are here so one starfield does not read as itself repeated;
						// they should not also send the stack fifteen ways when the canvas is
						// dragged. The rise is the drift, and keeps each layer's own angle.
						parallaxStyle = ParallaxStyle.ORTHOGONAL,
					),
				)
			}
		}

		/** The void behind the portal - vanilla's `Sampler0`. */
		val END_SKY: ResourceLocation = ResourceLocation.withDefaultNamespace("textures/environment/end_sky.png")

		/** The starfield the portal is stacked out of - vanilla's `Sampler1`, black but for its stars. */
		val END_PORTAL: ResourceLocation = ResourceLocation.withDefaultNamespace("textures/entity/end_portal.png")

		/** How many starfields the portal stacks - vanilla's own `EndPortalLayers` at full detail. */
		const val END_PORTAL_LAYERS = 15

		/** What [END_PORTAL] is sampled at when the shader's own scale is `1`. */
		private const val END_PORTAL_TILE = 2048f

		/**
		 * The portal's per-layer colours, packed RGB, in the shader's own order.
		 *
		 * Each is multiplied into that layer's sample and added, so they are far darker than they
		 * look: the brightness comes from fifteen of them summing, not from any one.
		 */
		private val END_PORTAL_COLORS = intArrayOf(
			0x06191C, 0x031817, 0x071A1A, 0x0C1C1D,
			0x111E19, 0x101620, 0x161D2A, 0x192717,
			0x1B2132, 0x191C30, 0x222326, 0x123E3C,
			0x322437, 0x0C5052, 0x34634D, 0x1550A9,
		)
	}
}

/**
 * A fixed-size viewport ([modifier]'s own size) over a single, arbitrarily large child, panned by
 * click-dragging anywhere inside it - the same "pan around a graph" interaction the vanilla
 * advancements screen (and Thaumcraft's Thaumonomicon, and quest-book mods generally) uses, built
 * on the same [Layout]/[Renderer] primitives [Scrollable] is, minus the scrollbar/lerp animation
 * ([NodeTreeView]'s node graph pans 1:1 with the drag, not eased). Content outside the viewport is
 * clipped via a scissor, matching how [Scrollable] hides its own overflowed content.
 *
 * The scroll wheel adjusts [PannableCanvasState.zoom] by [PannableCanvasState.ZOOM_STEP] per
 * notch, anchored on the cursor (see [PannableCanvasState.zoomBy]) - [content] itself decides what
 * "zoom" actually means for whatever it draws ([PannableCanvas] only owns the shared `zoom`
 * number/pan-math, not any particular rendering of it); [NodeTreeView] is the one consumer that
 * currently does anything with it.
 *
 * @param modifier Sizes and places the canvas - see [panelTexture] for what it applies to.
 * @param state The pan, zoom and full-screen state, held by the caller so it can reset them.
 * @param backgroundLayers The backdrop, drawn back to front and tiled across the whole viewport -
 *   the same "infinite paper" behind Thaumonomicon-style guide/skill-tree screens, and with several
 *   layers the depth those screens only imply. See [CanvasLayer]. A plain, unmoving background
 *   belongs on [modifier] instead (e.g. via [Panel]/[Surface]); a layer given here moves.
 * @param panelTexture/[panelVariant] A themed [Surface] frame drawn over the whole viewport (see
 *   [Surface]'s own `drawOverContent`), wrapping every [PannableCanvas] in a bordered panel by
 *   default. [modifier] applies to this outer frame. Pass `panelVariant = null` to opt out.
 * @param panelContentPadding How far the pannable viewport sits inset from [panelVariant]'s own
 *   edge, so its own corners don't peek through the border's transparent rounded corners. Ignored
 *   when [panelVariant] is `null`. Defaults to this theme's own nine-slice border thickness.
 * @param gestures Input handlers for the viewport itself, run after its corner buttons and ahead
 *   of its own pan and background click: a handler here that consumes a press or drag keeps it from
 *   panning. Unlike [modifier], these go with the viewport when it fills the screen, so this is
 *   where a caller's hover and key handling belong - and where anything that must reach empty
 *   canvas does, since [content] is only as big as itself.
 * @param onBackgroundClick Called for a click on the canvas that nothing inside claimed: with the
 *   button, where it landed on screen, and where in [content]'s own coordinates. A left press counts
 *   only if it did not travel, since one that did was a pan; any other button counts on the press.
 * @param fullscreenButton Whether the corner offers a button that fills the screen with the canvas.
 * @param extraButtons More corner buttons, drawn beside the full-screen one - see [CanvasButton].
 * @param content The single child being panned over, drawn at its own size.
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
	// Where the press landed, so a release can tell a click from the end of a pan - the two begin
	// identically and only the distance travelled separates them.
	val pressOrigin = remember { intArrayOf(0, 0) }
	val pressed = remember { booleanArrayOf(false) }
	// Read by the renderer and the press handler, which both run outside composition - so the
	// decision is stored rather than closed over.
	val showToggle = remember { booleanArrayOf(false) }
	// The corner strip, right to left: whatever the caller supplied, then the fullscreen toggle
	// nearest the edge. Rebuilt each composition and read by the renderer and the press handler,
	// which both run outside it.
	val cornerButtons = remember { mutableListOf<CanvasButton>() }
	// Where each corner button was last actually drawn, in screen coordinates, recorded by the
	// renderer and read by the press handler. The two used to derive that rectangle separately - the
	// renderer from its own draw position, the handler from the canvas's tracked origin - and in a
	// full-screen layer those disagree, which left the button visibly hovering and refusing to be
	// clicked. Sharing one rectangle makes drawn and clickable the same thing by construction.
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
						// A tile drawn at anything but its own size is being resampled, and with
						// nearest sampling a grid's own lines are what goes missing: a one-pixel
						// line survives or vanishes depending on where the ratio happens to put
						// it, which is why it shimmers at some scales and not others. Asking for
						// it smoothly costs a texture parameter and keeps every line present at
						// every size.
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
				// Panned-off content is scissored away; clip its input to match - see ClipToBoundsModifier.
				.clipToBounds()
				.onGloballyPositioned { state.originX = it.x; state.originY = it.y }
				.onPointerEvent<UINode>(PointerEventType.PRESS) { _, event ->
					val pressX = event.mouseX.toInt()
					val pressY = event.mouseY.toInt()

					// [state.originX]/[originY], never the node's own x/y: those are relative to the
					// parent, and every mouse coordinate here is absolute. Hit-testing against the
					// relative pair is what made the corner button hover (drawn from the absolute
					// render position) but refuse to be clicked.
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
					// Only the left button pans, so every other button's press is already a complete
					// click and there is nothing to wait for. Waiting for its release instead is what
					// left a right-click doing nothing: a release is only reliably delivered to
					// whatever claimed the press, and this press is deliberately left unclaimed so
					// the pan can have it.
					if (event.button != MouseButton.LEFT) {
						handler(event.button, pressX, pressY, pressX - state.originX - state.panX, pressY - state.originY - state.panY)
						event.consume()
						return@onPointerEvent
					}
					// A left press is only a *candidate* click - consuming it would take it away from
					// the pan that usually follows - so it is judged on release by how far it moved.
					pressed[0] = true
					pressOrigin[0] = pressX
					pressOrigin[1] = pressY
				}
				// GLOBAL_RELEASE with its own bounds check rather than the bounded RELEASE: the
				// press was deliberately left unconsumed so the pan could have it, and a release is
				// only reliably delivered to whatever claimed the press.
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
	 * The canvas and the panel frame around it.
	 *
	 * The corner button is **not** a laid-out sibling here. It is drawn by the canvas itself, in
	 * viewport coordinates, and hit-tested in the canvas's own press handler - see
	 * [drawFullscreenToggle]. Laying it out instead means asking a [Box] to align a 12px child
	 * against a child that sizes itself from its content, and a canvas's content is the whole graph:
	 * the box grows to the graph's width and the button lands off the far edge of it rather than in
	 * the panel's corner. Drawing it needs no layout to agree with anything.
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

	// The canvas itself is composed in exactly one place at a time. Full-screen, that place is the
	// layer; what stays behind inline is an empty box of the same size, so the menu around it does
	// not collapse and reflow while the canvas is away.
	if (state.fullscreen && canGoFullscreen) {
		Box(modifier = modifier) {}
	} else {
		framed(modifier)
	}

	DisposableEffect(state.fullscreen, layerManager) {
		if (!state.fullscreen || layerManager == null) return@DisposableEffect onDispose { }
		val dismiss = layerManager.push {
			// No key handling here. The screen itself takes escape and closes outright, so a
			// full-screen canvas is left the way it was entered: with its own corner button.
			Box(modifier = Modifier.fillMaxSize()) {
				framed(Modifier.fillMaxSize())
			}
		}
		onDispose { dismiss() }
	}
}

/**
 * Draws the corner control that takes a [PannableCanvas] full screen and back, at [left]/[top] in
 * screen coordinates.
 *
 * Four corner brackets rather than a glyph: it has to read at twelve pixels over whatever the graph
 * happens to be drawing underneath, and the font's own fullscreen glyphs are not in every resource
 * pack. Brackets pointing outward mean "make this bigger" and inward "put it back", the same idiom
 * a video player uses.
 *
 * @param expanded whether the canvas is currently full screen, which is what the brackets say.
 * @param hovered whether the pointer is over it, which brightens it.
 */
private fun GuiGraphics.drawFullscreenToggle(left: Int, top: Int, expanded: Boolean, hovered: Boolean) {
	val size = FULLSCREEN_BUTTON_SIZE
	val ink = if (hovered) TOGGLE_INK_HOVERED else TOGGLE_INK
	// Both states draw the same four L-brackets with their arms running inward; what differs is how
	// far in the corners sit. Hugging the plate's own corners reads as "fill the screen", pulled
	// toward the middle as "shrink back". Varying the *position* rather than the direction is what
	// keeps every arm inside the plate - arms running outward from an inset corner fall off the edge
	// and get clipped, which is how this came out showing the wrong one of the pair.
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
 * One control in a [PannableCanvas]'s corner strip.
 *
 * The caller paints its glyph and says what a click does; the canvas owns where it sits, its plate
 * and its hover state - so a strip of them lines up without each caller working out the geometry,
 * and none of them has to survive being laid out against a canvas that sizes itself from its
 * content.
 *
 * @property draw paints the glyph inside the square at `left`/`top`, in screen coordinates.
 * @property onClick what a press on it does.
 */
class CanvasButton(
	val draw: GuiGraphics.(left: Int, top: Int, hovered: Boolean) -> Unit,
	val onClick: () -> Unit,
)

/** A corner button's own plate, dark enough to read against a busy graph. */
private const val TOGGLE_BACKGROUND = 0xA0101418.toInt()

private const val TOGGLE_BACKGROUND_HOVERED = 0xC0202832.toInt()

private const val TOGGLE_INK = 0xFFB8C4D0.toInt()

private const val TOGGLE_INK_HOVERED = 0xFFFFFFFF.toInt()

/** How far each bracket's corner sits in from the plate's edge while collapsed - hard against it. */
private const val TOGGLE_INSET_COLLAPSED = 1

/** The same while expanded, pulled toward the middle so the pair reads as "shrink". */
private const val TOGGLE_INSET_EXPANDED = 3

/** How long each bracket arm runs from its corner. */
private const val TOGGLE_ARM = 4

/** How far [drawFullscreenToggle] sits in from the viewport's own top-right corner. */
private const val FULLSCREEN_BUTTON_INSET = 2

/** [drawFullscreenToggle]'s own square size. */
private const val FULLSCREEN_BUTTON_SIZE = 12

/**
 * How far a press may travel and still count as a click rather than the start of a pan - see
 * [PannableCanvas]'s own background click handling. A pan that happens to end where it started is
 * still a pan, but nothing done by hand lands inside this margin by accident.
 */
private const val CLICK_SLOP = 2


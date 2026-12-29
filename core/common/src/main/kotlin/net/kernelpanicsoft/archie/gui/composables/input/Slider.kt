package net.kernelpanicsoft.archie.gui.composables.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.animateFloat
import net.kernelpanicsoft.archie.gui.interaction.DragInteraction
import net.kernelpanicsoft.archie.gui.interaction.MutableInteractionSource
import net.kernelpanicsoft.archie.gui.interaction.collectIsFocusedAsState
import net.kernelpanicsoft.archie.gui.interaction.collectIsHoveredAsState
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.BoxMeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.LayoutNode
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.layout.Size
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.input.PointerEventType
import net.kernelpanicsoft.archie.gui.modifiers.input.focusable
import net.kernelpanicsoft.archie.gui.modifiers.input.hoverable
import net.kernelpanicsoft.archie.gui.modifiers.input.onDrag
import net.kernelpanicsoft.archie.gui.modifiers.input.onKeyEvent
import net.kernelpanicsoft.archie.gui.modifiers.input.onPointerEvent
import net.kernelpanicsoft.archie.gui.modifiers.sizeIn
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.composables.theme.WidgetState
import net.kernelpanicsoft.archie.gui.theme.ComposableTheme
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics
import org.lwjgl.glfw.GLFW
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** The size of the slider if the theme has no minimum size for `slider`. */
private const val SLIDER_MIN_WIDTH = 96
private const val SLIDER_MIN_HEIGHT = 20
/** The size of the thumb if the theme has no minimum size for `slider_handle`. */
private const val SLIDER_THUMB_WIDTH = 8
private const val SLIDER_THUMB_HEIGHT = 20
private const val SLIDER_TRACK_HEIGHT = 2

/** Fraction of the full 0f..1f range one arrow-key press moves, for a continuous (steps == 0) slider. */
private const val KEYBOARD_STEP_FALLBACK = 0.05f

/** Clamps a slider value into the normalized `0f..1f` range. */
internal fun normalizeSliderValue(value: Float): Float = value.coerceIn(0f, 1f)

/** Normalizes [value] then rounds it to the nearest of [steps] evenly spaced increments (no snapping when [steps] <= 0). */
internal fun snapSliderValue(value: Float, steps: Int): Float {
    if (steps <= 0) return normalizeSliderValue(value)
    val clamped = normalizeSliderValue(value)
    val stepSize = 1f / steps.toFloat()
    return (clamped / stepSize).roundToInt() * stepSize
}

/** Clamps a raw thumb x-position so the [thumbWidth]-wide thumb stays within the track bounds. */
internal fun resolveSliderThumbX(rawThumbX: Int, sliderX: Int, sliderWidth: Int, thumbWidth: Int = SLIDER_THUMB_WIDTH): Int {
    val minThumbX = sliderX
    val maxThumbX = (sliderX + sliderWidth - thumbWidth).coerceAtLeast(minThumbX)
    return rawThumbX.coerceIn(minThumbX, maxThumbX)
}

private fun resolveSliderStateName(theme: ComposableTheme, variant: String, enabled: Boolean, hovered: Boolean, dragging: Boolean, focused: Boolean): String =
    WidgetState.resolve(theme, variant, WidgetState.clicked(dragging), WidgetState.focused(hovered || focused), enabled = enabled)

/**
 * A slider without a look of its own. It can be focused with the keyboard and moved with the left and right arrow keys.
 *
 * @param value the value, from 0 to 1
 * @param onValueChange called with the new value whenever it moves
 * @param enabled whether it can be used
 * @param steps how many steps it has, or 0 to move freely
 * @param onValueChangeFinished called when a drag ends, and after an arrow key
 * @param content draws it, given its state and the value rounded to a step
 */
@Composable
fun SliderCore(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    steps: Int = 0,
    onValueChangeFinished: () -> Unit = {},
    content: @Composable (isHovered: Boolean, isDragging: Boolean, isFocused: Boolean, normalizedValue: Float) -> Unit,
) {
    val normalizedValue = snapSliderValue(value, steps)

    // Not collectIsDraggedAsState(), because onDrag has to know right away whether the drag started here.
    var dragging by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    fun updateFromPointer(node: LayoutNode, mouseX: Double) {
        val localX = (mouseX - node.absoluteCoords.x).toFloat()
        val fraction = if (node.width <= 1) 0f else localX / node.width.toFloat()
        onValueChange(snapSliderValue(fraction, steps))
    }

    Layout(
        name = "SliderCore",
        measurePolicy = remember { BoxMeasurePolicy(Alignment.CenterStart) },
        modifier = Modifier
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .onKeyEvent { _, event ->
                if (!enabled || !isFocused) return@onKeyEvent
                val step = if (steps > 0) 1f / steps else KEYBOARD_STEP_FALLBACK
                val delta = when (event.keyCode) {
                    GLFW.GLFW_KEY_LEFT -> -step
                    GLFW.GLFW_KEY_RIGHT -> step
                    else -> return@onKeyEvent
                }
                onValueChange(snapSliderValue(normalizedValue + delta, steps))
                onValueChangeFinished()
                event.consume(bypassSuperCall = true)
            }
            .hoverable(interactionSource, enabled = enabled)
            // Not Modifier.draggable(), which only reports movement. Pressing the track should move the thumb there.
            .onPointerEvent<LayoutNode>(PointerEventType.PRESS) { node, event ->
                if (!enabled) return@onPointerEvent
                dragging = true
                interactionSource.tryEmit(DragInteraction.Start)
                updateFromPointer(node, event.mouseX)
                event.consume(true)
            }
            .onDrag<LayoutNode> { node, event ->
                if (!enabled || !dragging) return@onDrag
                updateFromPointer(node, event.mouseX)
                event.consume()
            }
            .onPointerEvent<LayoutNode>(PointerEventType.GLOBAL_RELEASE) { _, _ ->
                if (!enabled || !dragging) return@onPointerEvent
                dragging = false
                interactionSource.tryEmit(DragInteraction.Stop)
                onValueChangeFinished()
            }
            .then(modifier),
    ) {
        content(hovered, dragging, isFocused, normalizedValue)
    }
}

/**
 * A slider.
 *
 * @param value the value, from 0 to 1
 * @param onValueChange called with the new value whenever it moves
 * @param enabled whether it can be used
 * @param variant the variant of the textures, see [ThemeVariants]
 * @param steps how many steps it has, or 0 to move freely
 * @param onValueChangeFinished called when a drag ends, and after an arrow key
 */
@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: String = ThemeVariants.DEFAULT,
    steps: Int = 0,
    onValueChangeFinished: () -> Unit = {},
) {
    val measurePolicy = remember { BoxMeasurePolicy(Alignment.CenterStart) }
    val theme = LocalTheme.current
    val trackTheme = theme.getComposableTheme("slider")
    val thumbTheme = theme.getComposableTheme("slider_handle")
    val fillTheme = theme.getComposableTheme("slider_fill")
    // A theme sets the sizes with min_size, or its textures would be stretched to the default ones.
    val sliderSize = trackTheme.minSize ?: Size(SLIDER_MIN_WIDTH, SLIDER_MIN_HEIGHT)
    val thumbSize = thumbTheme.minSize ?: Size(SLIDER_THUMB_WIDTH, SLIDER_THUMB_HEIGHT)
    val sizeModifier = Modifier.sizeIn(minWidth = sliderSize.width, minHeight = sliderSize.height)
    // In some themes the fill is as thick as the track. They set its height with min_size.
    val fillHeight = fillTheme.minSize?.height ?: SLIDER_TRACK_HEIGHT
    SliderCore(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        modifier = sizeModifier.then(modifier),
    ) { hovered, dragging, focused, normalizedValue ->
        // Grows the thumb slightly on hover/drag instead of it staying a fixed size regardless
        // of interaction, matching common slider affordance conventions.
        val thumbScale = animateFloat(
            targetValue = if (enabled && (hovered || dragging)) 1.25f else 1f,
            spec = AnimationSpec(durationMillis = 120.milliseconds),
        )
        Layout(
            name = "Slider",
            measurePolicy = measurePolicy,
            modifier = sizeModifier.then(modifier),
            renderer = object : Renderer {
                override fun render(
	                node: UINode,
	                x: Int,
	                y: Int,
	                guiGraphics: GuiGraphics,
	                mouseX: Int,
	                mouseY: Int,
	                partialTick: Float,
                ) = guiGraphics {
                    val trackY = y + (node.height - fillHeight) / 2
                    // The whole width, so that the fill reaches both ends. resolveSliderThumbX keeps the thumb inside.
                    val trackStart = x
                    val trackEnd = x + node.width
                    val availableTrack = (trackEnd - trackStart).coerceAtLeast(1)
                    val fillEnd = trackStart + (availableTrack * normalizedValue).roundToInt()
                    val thumbX = resolveSliderThumbX(
                        rawThumbX = fillEnd - (thumbSize.width / 2),
                        sliderX = x,
                        sliderWidth = node.width,
                        thumbWidth = thumbSize.width,
                    )
                    val thumbY = y + (node.height - thumbSize.height) / 2

                    val stateName = resolveSliderStateName(trackTheme, variant, enabled, hovered, dragging, focused)
                    node.renderState = stateName
                    val trackState = trackTheme.getState(stateName, variant)
                    val thumbState = thumbTheme.getState(stateName, variant)
                    val fillState = fillTheme.getState(WidgetState.resolve(fillTheme, variant, enabled = enabled), variant)

                    drawThemeState(trackState, x, y, node.width, node.height)
                    if (fillEnd > trackStart) {
                        drawThemeState(fillState, trackStart, trackY, fillEnd - trackStart, fillHeight)
                    }

                    val drawThumbWidth = (thumbSize.width * thumbScale).roundToInt()
                    val drawThumbHeight = (thumbSize.height * thumbScale).roundToInt()
                    drawThemeState(
                        thumbState,
                        thumbX + (thumbSize.width - drawThumbWidth) / 2,
                        thumbY + (thumbSize.height - drawThumbHeight) / 2,
                        drawThumbWidth,
                        drawThumbHeight,
                    )
                }
            },
        )
    }
}




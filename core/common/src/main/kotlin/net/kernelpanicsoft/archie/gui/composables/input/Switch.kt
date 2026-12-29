package net.kernelpanicsoft.archie.gui.composables.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.Easings
import net.kernelpanicsoft.archie.gui.animation.animateInt
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.composables.theme.WidgetState
import net.kernelpanicsoft.archie.gui.interaction.MutableInteractionSource
import net.kernelpanicsoft.archie.gui.interaction.collectIsFocusedAsState
import net.kernelpanicsoft.archie.gui.interaction.collectIsHoveredAsState
import net.kernelpanicsoft.archie.gui.layout.BoxMeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Size
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.input.toggleable
import net.kernelpanicsoft.archie.gui.modifiers.sizeIn
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.ComposableTheme
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics
import kotlin.time.Duration.Companion.milliseconds

/** The size of the track if the theme has no minimum size for `switch_track`. */
private const val SWITCH_MIN_WIDTH = 34
private const val SWITCH_MIN_HEIGHT = 18
/** The space between the thumb and the edge if the theme has no padding for `switch_track`. */
private const val SWITCH_PADDING = 2
/** The size of the thumb if the theme has no minimum size for `switch_thumb`. */
private const val SWITCH_THUMB_SIZE = 14

/** Clamps a raw thumb x-offset so the [thumbWidth]-wide thumb stays within the track, respecting [padding]. */
internal fun resolveSwitchThumbOffset(thumbOffset: Int, trackWidth: Int, thumbWidth: Int = SWITCH_THUMB_SIZE, padding: Int = SWITCH_PADDING): Int {
    val minOffset = padding
    val maxOffset = (trackWidth - thumbWidth - padding).coerceAtLeast(minOffset)
    return thumbOffset.coerceIn(minOffset, maxOffset)
}

/** A switch without a look of its own. It can be focused with the keyboard and toggled with Enter or Space. */
@Composable
fun SwitchCore(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    content: @Composable (modifier: Modifier, isHovered: Boolean, isFocused: Boolean, checked: Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val toggleableModifier = Modifier.toggleable(
        value = checked,
        enabled = enabled,
        interactionSource = interactionSource,
        onValueChange = onCheckedChange,
    )

    content(toggleableModifier, isHovered, isFocused, checked)
}

/**
 * A switch that can be on or off.
 *
 * @param checked whether it's on
 * @param onCheckedChange called with the new value when it's clicked
 * @param enabled whether it can be used
 * @param trackTexture the theme texture of the track
 * @param thumbTexture the theme texture of the part that moves
 * @param variant the variant of both textures, see [ThemeVariants]
 */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trackTexture: String = "switch_track",
    thumbTexture: String = "switch_thumb",
    variant: String = ThemeVariants.DEFAULT,
) {
    val theme = LocalTheme.current
    val trackTheme = theme.getComposableTheme(trackTexture)
    val thumbTheme = theme.getComposableTheme(thumbTexture)
    val measurePolicy = remember { BoxMeasurePolicy(Alignment.CenterStart) }
    // A theme sets the sizes with min_size, and how close the thumb is to the edge with content_padding, or its
    // textures would be stretched to the default sizes.
    val trackSize = trackTheme.minSize ?: Size(SWITCH_MIN_WIDTH, SWITCH_MIN_HEIGHT)
    val thumbSize = thumbTheme.minSize ?: Size(SWITCH_THUMB_SIZE, SWITCH_THUMB_SIZE)
    val padding = trackTheme.contentPadding?.horizontal ?: SWITCH_PADDING
    val sizeModifier = Modifier.sizeIn(minWidth = trackSize.width, minHeight = trackSize.height)
    val thumbOffset = animateInt(
        targetValue = if (checked) trackSize.width - thumbSize.width - padding else padding,
        spec = AnimationSpec(durationMillis = 140.milliseconds, easing = Easings.OutCubic),
    )

    SwitchCore(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
    ) { switchModifier, hovered, focused, currentChecked ->
        Layout(
            name = "Switch",
            measurePolicy = measurePolicy,
            modifier = switchModifier.then(sizeModifier).then(modifier),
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
                    val trackStateKey = WidgetState.resolve(
                        trackTheme, variant,
                        WidgetState.clicked(currentChecked), WidgetState.focused(hovered || focused),
                        enabled = enabled,
                    )
                    node.renderState = trackStateKey
                    val trackState = trackTheme.getState(trackStateKey, variant)
                    val thumbState = thumbTheme.getState(
                        WidgetState.resolve(thumbTheme, variant, enabled = enabled),
                        variant
                    )

                    drawThemeState(trackState, x, y, node.width, node.height)

                    val thumbX = x + resolveSwitchThumbOffset(thumbOffset, node.width, thumbSize.width, padding)
                    val thumbY = y + ((node.height - thumbSize.height) / 2)
                    drawThemeState(thumbState, thumbX, thumbY, thumbSize.width, thumbSize.height)
                }
            },
        )
    }
}


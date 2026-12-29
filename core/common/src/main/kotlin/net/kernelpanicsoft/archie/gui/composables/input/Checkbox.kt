package net.kernelpanicsoft.archie.gui.composables.input

import androidx.compose.runtime.*
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.Easings
import net.kernelpanicsoft.archie.gui.animation.animatePulse
import net.kernelpanicsoft.archie.gui.composables.theme.WidgetState
import net.kernelpanicsoft.archie.gui.interaction.MutableInteractionSource
import net.kernelpanicsoft.archie.gui.interaction.collectIsFocusedAsState
import net.kernelpanicsoft.archie.gui.interaction.collectIsHoveredAsState
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.BoxMeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.input.toggleable
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.theme.intrinsicSizeModifier
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * A checkbox. For one that looks different, use [CheckboxCore].
 *
 * @param checked whether it's checked
 * @param enabled whether it can be used
 * @param texture the theme texture
 * @param variant the variant of the texture, see [ThemeVariants]
 * @param onCheckedChange called with the new value when it's clicked
 */
@Composable
fun Checkbox(
    checked: Boolean = false,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    texture: String = "checkbox",
    variant: String = ThemeVariants.DEFAULT,
    onCheckedChange: (Boolean) -> Unit,
) {
    val theme = LocalTheme.current
    val composableTheme = theme.getComposableTheme(texture)
    val sizeModifier = composableTheme.intrinsicSizeModifier()
    // The tick grows a little and settles when it changes. Drawing only, the size stays the same.
    val pop = animatePulse(
        key = checked,
        spec = AnimationSpec(durationMillis = 160.milliseconds, easing = Easings.OutBack),
    )

    CheckboxCore(
        checked = checked,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
    ) { checkboxModifier, isHovered, isFocused ->
        Layout(
            name = "Checkbox",
            measurePolicy = BoxMeasurePolicy(Alignment.Center),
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
                ) = guiGraphics {
                    val stateKey = WidgetState.resolve(
                        composableTheme, variant,
                        WidgetState.clicked(checked), WidgetState.focused(isHovered || isFocused),
                        enabled = enabled,
                    )
                    node.renderState = stateKey
                    val state = composableTheme.getState(stateKey, variant)

                    val drawWidth = (node.width * pop).roundToInt()
                    val drawHeight = (node.height * pop).roundToInt()
                    drawThemeState(
                        state,
                        x + (node.width - drawWidth) / 2,
                        y + (node.height - drawHeight) / 2,
                        drawWidth,
                        drawHeight,
                    )
                }
            },
            modifier = checkboxModifier.then(sizeModifier).then(modifier)
        )
    }
}

/**
 * A checkbox without a look of its own. It can be focused with the keyboard and toggled with Enter or Space.
 * ```kotlin
 * var checked by remember { mutableStateOf(false) }
 * CheckboxCore(checked = checked, onCheckedChange = { checked = it }) { modifier, isHovered, isFocused ->
 *     Box(modifier = modifier.size(16, 16).background(if (checked) KColor.GREEN else KColor.GRAY))
 * }
 * ```
 *
 * @param checked whether it's checked
 * @param enabled whether it can be used
 * @param onCheckedChange called with the new value when it's clicked
 * @param content draws it. The modifier it's given handles the input, and has to be used.
 */
@Composable
fun CheckboxCore(
    checked: Boolean = false,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    content: @Composable (modifier: Modifier, isHovered: Boolean, isFocused: Boolean) -> Unit,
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

    content(toggleableModifier, isHovered, isFocused)
}

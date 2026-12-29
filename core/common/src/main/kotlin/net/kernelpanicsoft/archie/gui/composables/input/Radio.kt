package net.kernelpanicsoft.archie.gui.composables.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.Easings
import net.kernelpanicsoft.archie.gui.animation.animatePulse
import net.kernelpanicsoft.archie.gui.composables.basic.Label
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.composables.theme.WidgetState
import net.kernelpanicsoft.archie.gui.interaction.MutableInteractionSource
import net.kernelpanicsoft.archie.gui.interaction.collectIsFocusedAsState
import net.kernelpanicsoft.archie.gui.interaction.collectIsHoveredAsState
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Arrangement
import net.kernelpanicsoft.archie.gui.layout.BoxMeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Column
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.layout.Row
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.input.selectable
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.theme.intrinsicSizeModifier
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * A radio button without a look of its own. It can be focused with the keyboard and selected with Enter or Space.
 *
 * @param selected whether it's selected
 * @param onSelect called when it's clicked and isn't selected yet
 * @param enabled whether it can be used
 * @param content draws it. The modifier it's given handles the input, and has to be used.
 */
@Composable
fun RadioButtonCore(
    selected: Boolean,
    onSelect: () -> Unit,
    enabled: Boolean = true,
    content: @Composable (modifier: Modifier, isHovered: Boolean, isFocused: Boolean, selected: Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val selectableModifier = Modifier.selectable(
        selected = selected,
        enabled = enabled,
        interactionSource = interactionSource,
        onClick = { if (!selected) onSelect() },
    )

    content(selectableModifier, isHovered, isFocused, selected)
}

/**
 * A radio button. For several with labels, use [RadioGroup].
 *
 * @param selected whether it's selected
 * @param onSelect called when it's clicked and isn't selected yet
 * @param enabled whether it can be used
 * @param texture the theme texture
 * @param variant the variant of the texture, see [ThemeVariants]
 */
@Composable
fun RadioButton(
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    texture: String = "radio",
    variant: String = ThemeVariants.DEFAULT,
) {
    val theme = LocalTheme.current
    val composableTheme = theme.getComposableTheme(texture)
    val measurePolicy = remember { BoxMeasurePolicy(Alignment.Center) }
    val sizeModifier = composableTheme.intrinsicSizeModifier()
    // The dot grows a little and settles when it changes. Drawing only, the size stays the same.
    val pop = animatePulse(
        key = selected,
        spec = AnimationSpec(durationMillis = 160.milliseconds, easing = Easings.OutBack),
    )

    RadioButtonCore(
        selected = selected,
        onSelect = onSelect,
        enabled = enabled,
    ) { radioModifier, hovered, focused, currentSelected ->
        Layout(
            name = "RadioButton",
            measurePolicy = measurePolicy,
            modifier = radioModifier.then(sizeModifier).then(modifier),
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
                    val stateKey = WidgetState.resolve(
                        composableTheme, variant,
                        WidgetState.clicked(currentSelected), WidgetState.focused(hovered || focused),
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
        )
    }
}

/** A single labeled choice within a [RadioGroup]. */
data class RadioOption<T>(
    val value: T,
    val label: Component,
    val enabled: Boolean = true,
)

/**
 * Several [RadioButton]s with labels, of which one can be selected.
 *
 * @param options the options, in order
 * @param selected the value selected, or `null` for none
 * @param onSelected called with the value of the option that was selected
 * @param optionSpacing the space between options, in pixels
 */
@Composable
fun <T> RadioGroup(
    options: List<RadioOption<T>>,
    selected: T?,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    optionSpacing: Int = 3,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(optionSpacing)) {
        options.forEach { option ->
            Row(horizontalArrangement = Arrangement.spacedBy(4), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = option.value == selected,
                    enabled = option.enabled,
                    onSelect = { onSelected(option.value) },
                )
                Label(option.label)
            }
        }
    }
}


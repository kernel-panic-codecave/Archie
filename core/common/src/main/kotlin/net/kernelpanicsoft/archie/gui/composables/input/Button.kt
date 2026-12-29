package net.kernelpanicsoft.archie.gui.composables.input

import androidx.compose.runtime.*
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.Easings
import net.kernelpanicsoft.archie.gui.animation.animateInt
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.composables.theme.WidgetState
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.BoxMeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.DebugModifier
import net.kernelpanicsoft.archie.gui.modifiers.position.offset
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.theme.contentPaddingModifier
import net.kernelpanicsoft.archie.gui.theme.intrinsicSizeModifier
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.time.Duration.Companion.milliseconds

/**
 * A button. For one that looks different, use [ButtonCore].
 *
 * @param onClick called when it's pressed
 * @param enabled whether it can be used
 * @param texture the theme texture
 * @param variant the variant of the texture, see [ThemeVariants]
 * @param ignoreMinSize whether [modifier] can make it smaller than the theme's minimum size. It then has no padding
 *   either. Without this, a button that is given a smaller size isn't drawn at all.
 * @param content what's on the button, such as a [Text][net.kernelpanicsoft.archie.gui.composables.basic.Text]
 */
@Composable
fun Button(
	onClick: (UINode) -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	texture: String = "button",
	variant: String = ThemeVariants.DEFAULT,
	ignoreMinSize: Boolean = false,
	content: @Composable () -> Unit = {}
) {
    val theme = LocalTheme.current
    val composableTheme = theme.getComposableTheme(texture)
    val measurePolicy = remember { BoxMeasurePolicy(Alignment.Center) }

    ButtonCore(
        onClick,
        modifier,
        enabled
    ) { isHovered, isPressed, isFocused ->
        val pressOffset = animateInt(
            targetValue = if (isPressed) 1 else 0,
            spec = AnimationSpec(durationMillis = 90.milliseconds, easing = Easings.OutCubic),
        )

        Layout(
            name = "Button",
            content = content,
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
                ) = guiGraphics {
                    val stateKey = WidgetState.resolve(
                        composableTheme, variant,
                        WidgetState.clicked(isPressed), WidgetState.focused(isHovered || isFocused),
                        enabled = enabled,
                    )
                    node.renderState = stateKey
                    val state = composableTheme.getState(stateKey, variant)

                    drawThemeState(state, x, y, node.width, node.height)
                }
            },
            modifier = modifier
                .then(composableTheme.intrinsicSizeModifier(ignoreMinSize))
                .then(if (ignoreMinSize) Modifier else composableTheme.contentPaddingModifier())
                .offset(x = 0, y = pressOffset)
        )
    }
}

@Composable
fun TextButton(
	text: Component,
	color: KColor = LocalTheme.current.lightTextColor,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	texture: String = "button",
	variant: String = ThemeVariants.DEFAULT,
	onClick: (UINode) -> Unit,
) = Button(
   modifier = modifier,
   enabled = enabled,
   texture = texture,
   variant = variant,
   onClick = onClick,
) {
	Text(text, dropShadow = false, color = color)
}


/**
 * A button without a look of its own. It can be focused with the keyboard and pressed with Enter or Space.
 * ```kotlin
 * ButtonCore(onClick = { println("Clicked!") }) { isHovered, isPressed, isFocused ->
 *     Box(Modifier.background(if (isHovered) KColor.LIGHT_GRAY else KColor.GRAY).size(80, 20)) {
 *         Text(Component.literal("Click me"))
 *     }
 * }
 * ```
 *
 * @param onClick called when it's pressed
 * @param enabled whether it can be used
 * @param content draws it, given whether it's hovered, pressed and focused
 */
@Composable
fun ButtonCore(
	onClick: (UINode) -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	content: @Composable (isHovered: Boolean, isPressed: Boolean, isFocused: Boolean) -> Unit,
) {
    Clickable(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .then(DebugModifier(strs = listOf("Enabled: $enabled")))
            .then(modifier),
        content = content,
    )
}

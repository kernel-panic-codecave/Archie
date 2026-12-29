package net.kernelpanicsoft.archie.gui.composables.basic

import androidx.compose.runtime.Composable
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.layout.Size
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.kernelpanicsoft.archie.gui.util.extension.pose
import net.kernelpanicsoft.archie.util.requireMinecraftClient
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/**
 * The size of [text] in pixels when drawn with [Text].
 *
 * @param scale the font scale
 */
fun getTextSize(
    text: Component,
    scale: Float = 1f,
    font: Font = requireMinecraftClient.font,
): Size = Size((font.width(text) * scale).toInt(), (font.lineHeight * scale).toInt())

/**
 * Text in Minecraft's font.
 * ```kotlin
 * Text(Component.literal("Hello!"), fontScale = 1.5f, color = KColor.YELLOW)
 * ```
 *
 * @param text the text to show
 * @param fontScale scales the text, with 1 being the normal size
 * @param color its colour, by default the theme's light text colour
 * @param dropShadow whether it has a shadow
 */
@Composable
fun Text(
    text: Component,
    fontScale: Float = 1f,
    font: Font = requireMinecraftClient.font,
    color: KColor = LocalTheme.current.lightTextColor,
    dropShadow: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Layout(
        name = "Text",
        measurePolicy = { _, _, constraints ->
            val textSize = getTextSize(text, fontScale, font)
            MeasureResult(
                textSize.width.coerceIn(constraints.minWidth, constraints.maxWidth),
                textSize.height.coerceIn(constraints.minHeight, constraints.maxHeight),
            ) {}
        },
        renderer = object : Renderer {
            override fun render(
	            node: UINode,
	            x: Int, y: Int,
	            guiGraphics: GuiGraphics,
	            mouseX: Int, mouseY: Int,
	            partialTick: Float,
            ) = guiGraphics {
                if (fontScale != 1f)
                {
                    pose {
                        scale(fontScale, fontScale, fontScale)
                        translate(x / fontScale, y / fontScale, 0f)
                        drawString(font, text, 0, 0, color.argb, dropShadow)
                    }
                } else
                {
                    drawString(font, text, x, y, color.argb, dropShadow)
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
fun Label(
    text: Component,
    fontScale: Float = 1f,
    font: Font = requireMinecraftClient.font,
    color: KColor = LocalTheme.current.darkTextColor,
    dropShadow: Boolean = false,
    modifier: Modifier = Modifier,
) = Text(
    text = text,
    fontScale = fontScale,
    font = font,
    color = color,
    dropShadow = dropShadow,
    modifier = modifier,
)
package net.kernelpanicsoft.archie.gui.composables.basic

import androidx.compose.runtime.Composable
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.DebugModifier
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.resources.ResourceLocation

/**
 * Draws part of a texture. It has no size of its own, so set one with [modifier]. All other sizes are in
 * texture pixels.
 *
 * @param loc the texture file
 * @param uOffset the left edge of the part to draw
 * @param vOffset the top edge of the part to draw
 * @param u the width of the part to draw
 * @param v the height of the part to draw
 * @param textureWidth the width of the whole texture
 * @param textureHeight the height of the whole texture
 */
@Composable
fun Texture(
    loc: ResourceLocation,
    uOffset: Float,
    vOffset: Float,
    u: Int,
    v: Int,
    textureWidth: Int,
    textureHeight: Int,
    modifier: Modifier = Modifier,
) {
    Layout(
        name = "Texture",
        measurePolicy = { _, _, constraints ->
            MeasureResult(constraints.minWidth, constraints.minHeight) {}
        },
        renderer = object : Renderer {
            override fun render(
	            node: UINode, x: Int, y: Int,
	            guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
            ) = guiGraphics {
                blit(loc, x, y, node.width, node.height, uOffset, vOffset, u, v, textureWidth, textureHeight)
            }
        },
        modifier = Modifier.then(DebugModifier(strs = listOf(loc.toString()))).then(modifier),
    )
}
